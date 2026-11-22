package de.rci.documents.review;

import de.rci.ingredients.IngredientInput;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** Legt eine neue Zutat an und ordnet sie der Position zu (FR-UI-7). */
public record NewIngredientInput(@NotNull Long lineId, @NotNull @Valid IngredientInput ingredient) {
}
