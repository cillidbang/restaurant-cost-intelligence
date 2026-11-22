package de.rci.recipes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Rezept mit aktueller Version und Kalkulation. {@code dishId}: Rezept gehört zu einem Gericht (sonst null). */
public record RecipeView(long id, String name, int version, Instant validFrom, BigDecimal yieldQuantity,
        YieldUnit yieldUnit, List<RecipeInput.Component> components, Cost cost, BigDecimal costPerYieldUnit,
        Long dishId, List<String> usedIn) {
}
