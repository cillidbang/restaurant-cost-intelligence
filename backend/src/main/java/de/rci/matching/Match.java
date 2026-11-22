package de.rci.matching;

import de.rci.ingredients.PackageDefinition;

/**
 * Zuordnungsvorschlag für eine Warenposition. {@code source}: ALIAS (bestätigt) oder LLM_PROPOSAL.
 * Bei {@code ingredientId == null} schlägt {@code newIngredientName}/{@code newIngredientBaseUnit} eine neue Zutat vor.
 */
public record Match(int position, Long ingredientId, String source, PackageDefinition packageDefinition,
        String newIngredientName, String newIngredientBaseUnit) {
}
