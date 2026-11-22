package de.rci.prices.internal;

import de.rci.ingredients.IngredientUsage;
import de.rci.prices.CalculationPrice;
import de.rci.prices.PricePoint;
import de.rci.prices.Prices;
import de.rci.prices.SupplierPrice;
import de.rci.prices.PurchaseRecord;
import de.rci.suppliers.SuppliersMerged;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.List;
import java.util.Optional;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
class PriceService implements Prices, IngredientUsage {

    private final PurchasePriceRepository repository;
    private final Clock clock;
    private final de.rci.shared.Settings settings;

    PriceService(PurchasePriceRepository repository, Clock clock, de.rci.shared.Settings settings) {
        this.repository = repository;
        this.clock = clock;
        this.settings = settings;
    }

    @Override
    public int windowDays() {
        return settings.priceWindowDays();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CalculationPrice> calculationPrice(long ingredientId, LocalDate date) {
        return Optional.ofNullable(calculationPrices(List.of(ingredientId), date).get(ingredientId));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, CalculationPrice> calculationPrices(Collection<Long> ingredientIds, LocalDate date) {
        if (ingredientIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<PurchasePrice>> byIngredient = repository.upTo(Set.copyOf(ingredientIds), date).stream()
                .collect(Collectors.groupingBy(p -> p.ingredientId));
        Map<Long, CalculationPrice> result = new HashMap<>();
        byIngredient.forEach((id, records) -> calculate(id, records, date).ifPresent(c -> result.put(id, c)));
        return result;
    }

    /** Gewichteter Durchschnitt Σ Betrag / Σ Grundmenge im Fenster (from, to]; leer ohne positive Menge. */
    static Optional<BigDecimal> weightedAverage(List<PurchasePrice> records, LocalDate from, LocalDate to) {
        BigDecimal amount = BigDecimal.ZERO;
        BigDecimal quantity = BigDecimal.ZERO;
        for (PurchasePrice p : records) {
            if (p.priceDate.isAfter(from) && !p.priceDate.isAfter(to)) {
                amount = amount.add(p.effectiveAmount);
                quantity = quantity.add(p.baseQuantity);
            }
        }
        return quantity.signum() > 0
                ? Optional.of(amount.divide(quantity, MathContext.DECIMAL64).setScale(6, RoundingMode.HALF_UP))
                : Optional.empty();
    }

    private Optional<CalculationPrice> calculate(long id, List<PurchasePrice> records, LocalDate date) {
        int windowDays = windowDays();
        Optional<PurchasePrice> last = records.stream().filter(p -> p.normalizedPrice != null && p.baseQuantity.signum() > 0)
                .findFirst();
        if (last.isEmpty()) {
            return Optional.empty();
        }
        Optional<BigDecimal> current = weightedAverage(records, date.minusDays(windowDays), date);
        Optional<BigDecimal> previous = weightedAverage(records, date.minusDays(2L * windowDays), date.minusDays(windowDays));
        BigDecimal price = current.orElse(last.get().normalizedPrice);
        BigDecimal change = current.isPresent() && previous.isPresent() && previous.get().signum() != 0
                ? current.get().divide(previous.get(), MathContext.DECIMAL64).subtract(BigDecimal.ONE).movePointRight(2)
                        .setScale(1, RoundingMode.HALF_UP)
                : null;
        return Optional.of(new CalculationPrice(id, price, current.isEmpty(), last.get().priceDate,
                last.get().normalizedPrice, previous.orElse(null), change, windowDays));
    }

    @Override
    @Transactional(readOnly = true)
    public List<PricePoint> history(long ingredientId) {
        return repository.findByIngredientIdOrderByPriceDateDescIdDesc(ingredientId).stream()
                .map(p -> new PricePoint(p.id, p.priceDate, p.supplierId, p.documentId, p.baseQuantity,
                        p.effectiveAmount, p.normalizedPrice, p.supersededAt != null))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<SupplierPrice> bySupplier(long ingredientId, LocalDate date) {
        int windowDays = windowDays();
        Map<Long, List<PurchasePrice>> bySupplier = repository.upTo(List.of(ingredientId), date).stream()
                .collect(Collectors.groupingBy(p -> p.supplierId));
        List<SupplierPrice> result = new ArrayList<>();
        bySupplier.forEach((supplierId, records) -> records.stream()
                .filter(p -> p.normalizedPrice != null && p.baseQuantity.signum() > 0).findFirst()
                .ifPresent(last -> result.add(new SupplierPrice(supplierId, last.normalizedPrice, last.priceDate,
                        weightedAverage(records, date.minusDays(windowDays), date).orElse(null)))));
        result.sort(java.util.Comparator.comparing(SupplierPrice::lastPrice));
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<BigDecimal> normalizedPriceOfLine(long lineItemId) {
        return repository.findFirstByLineItemIdAndSupersededAtIsNull(lineItemId).map(p -> p.normalizedPrice);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(long revisionId, List<PurchaseRecord> records) {
        if (repository.existsByRevisionId(revisionId)) {
            return;
        }
        for (PurchaseRecord r : records) {
            var p = new PurchasePrice();
            p.ingredientId = r.ingredientId();
            p.supplierId = r.supplierId();
            p.lineItemId = r.lineItemId();
            p.revisionId = r.revisionId();
            p.documentId = r.documentId();
            p.priceDate = r.priceDate();
            p.baseQuantity = r.baseQuantity().setScale(6, RoundingMode.HALF_UP);
            p.effectiveAmount = r.effectiveAmount().setScale(4, RoundingMode.HALF_UP);
            p.normalizedPrice = r.baseQuantity().signum() == 0 ? null
                    : r.effectiveAmount().divide(r.baseQuantity(), MathContext.DECIMAL64).setScale(6, RoundingMode.HALF_UP);
            repository.save(p);
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void supersede(long revisionId) {
        var now = clock.instant();
        for (PurchasePrice p : repository.findByRevisionId(revisionId)) {
            if (p.supersededAt == null) {
                p.supersededAt = now;
            }
        }
    }

    @Override
    public Optional<String> usage(long ingredientId) {
        long n = repository.countByIngredientId(ingredientId);
        return n == 0 ? Optional.empty() : Optional.of("es gibt " + n + " Preisdatensätze");
    }

    @Override
    public boolean locksBaseUnit(long ingredientId) {
        return repository.countByIngredientId(ingredientId) > 0;
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    void on(SuppliersMerged event) {
        repository.moveSupplier(event.sourceId(), event.targetId());
    }

}
