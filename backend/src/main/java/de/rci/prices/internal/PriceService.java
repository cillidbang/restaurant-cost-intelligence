package de.rci.prices.internal;

import de.rci.ingredients.IngredientUsage;
import de.rci.prices.Prices;
import de.rci.prices.PurchaseRecord;
import de.rci.suppliers.SuppliersMerged;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Clock;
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

    PriceService(PurchasePriceRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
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
