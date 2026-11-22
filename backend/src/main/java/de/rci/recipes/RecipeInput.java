package de.rci.recipes;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/** Rezept mit Ausbeute und Bestandteilen; jede Änderung erzeugt eine neue Rezeptversion (FR-RCP-2). */
public record RecipeInput(@NotBlank @Size(max = 120) String name,
        @NotNull @DecimalMin(value = "0", inclusive = false) BigDecimal yieldQuantity, @NotNull YieldUnit yieldUnit,
        @NotNull @Valid List<Component> components) {

    /** Genau eins von {@code ingredientId} und {@code baseRecipeId}. {@code usablePercent}: Verwertbarkeit, Standard 100. */
    @Schema(name = "ComponentInput")
    public record Component(Long ingredientId, Long baseRecipeId,
            @NotNull @DecimalMin(value = "0", inclusive = false) BigDecimal quantity, @NotNull ComponentUnit unit,
            @DecimalMin(value = "1") @DecimalMax(value = "100") BigDecimal usablePercent) {
    }
}
