package de.rci.recipes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record RecipeVersionView(int number, Instant validFrom, BigDecimal yieldQuantity, YieldUnit yieldUnit,
        List<RecipeInput.Component> components) {
}
