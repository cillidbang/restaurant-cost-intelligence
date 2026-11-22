package de.rci.ingredients;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record IngredientInput(@NotBlank @Size(max = 120) String name, @NotNull BaseUnit baseUnit,
        @DecimalMin(value = "0", inclusive = false) BigDecimal densityKgPerL,
        @DecimalMin(value = "0", inclusive = false) BigDecimal pieceWeightKg) {
}
