package de.rci.recipes;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;

/**
 * Gericht mit Kalkulation (FR-RCP-4…9). {@code costRatio} = Rezeptkosten / Nettoverkaufspreis,
 * {@code contributionMargin} = Deckungsbeitrag I. {@code thresholds}: ab welchem Kalkulationspreis einer Zutat das
 * Ziel verfehlt wird.
 */
public record DishView(long id, String name, DishInput.Category category, BigDecimal grossPrice, BigDecimal vatRate,
        BigDecimal netPrice, long recipeId, int recipeVersion, List<RecipeInput.Component> components, Cost cost,
        BigDecimal costRatio, BigDecimal contributionMargin, BigDecimal targetCostRatio, boolean targetOverridden,
        boolean overTarget, List<Threshold> thresholds) {

    @Schema(name = "PriceThreshold")
    public record Threshold(long ingredientId, String ingredientName, BigDecimal currentPrice, BigDecimal maxPrice,
            BigDecimal quantityPerPortion, String unit) {
    }
}
