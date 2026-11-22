package de.rci.recipes;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/**
 * Gericht = Rezept für 1 Portion + Bruttoverkaufspreis + MwSt-Satz (FR-RCP-4). {@code vatRate} leer → 7 % Speise,
 * 19 % Getränk. {@code targetCostRatio} leer → systemweite Ziel-Wareneinsatzquote.
 */
public record DishInput(@NotBlank @Size(max = 120) String name, @NotNull Category category,
        @NotNull @DecimalMin(value = "0", inclusive = false) BigDecimal grossPrice,
        @DecimalMin("0") @DecimalMax("100") BigDecimal vatRate,
        @DecimalMin(value = "0", inclusive = false) @DecimalMax("1") BigDecimal targetCostRatio,
        @NotNull @Valid List<RecipeInput.Component> components) {

    public enum Category {
        FOOD, DRINK
    }
}
