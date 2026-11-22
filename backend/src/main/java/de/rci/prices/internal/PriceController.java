package de.rci.prices.internal;

import de.rci.prices.CalculationPrice;
import de.rci.prices.PricePoint;
import de.rci.prices.Prices;
import de.rci.prices.SupplierPrice;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/prices")
@Tag(name = "prices")
class PriceController {

    /** Preisübersicht einer Zutat für die Zutatenseite (FR-PRC-5/6, FR-UI-11). */
    record IngredientPrices(CalculationPrice calculation, List<SupplierPrice> bySupplier, List<PricePoint> history) {
    }

    private final Prices prices;
    private final Clock clock;

    PriceController(Prices prices, Clock clock) {
        this.prices = prices;
        this.clock = clock;
    }

    @GetMapping("/ingredients/{ingredientId}")
    IngredientPrices getIngredientPrices(@PathVariable long ingredientId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        LocalDate d = date == null ? LocalDate.now(clock) : date;
        return new IngredientPrices(prices.calculationPrice(ingredientId, d).orElse(null),
                prices.bySupplier(ingredientId, d), prices.history(ingredientId));
    }

    /** Kalkulationspreise mehrerer Zutaten (Zutatenliste, Kalkulation). */
    @GetMapping("/calculation")
    Collection<CalculationPrice> listCalculationPrices(@RequestParam List<Long> ingredientIds,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return prices.calculationPrices(ingredientIds, date == null ? LocalDate.now(clock) : date).values();
    }
}
