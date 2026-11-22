package de.rci.recipes.internal;

import de.rci.recipes.ComponentUnit;
import de.rci.recipes.RecipeInput;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.math.BigDecimal;

@Embeddable
class ComponentEntry {

    @Column(name = "ingredient_id")
    Long ingredientId;

    @Column(name = "base_recipe_id")
    Long baseRecipeId;

    BigDecimal quantity;

    @Enumerated(EnumType.STRING)
    ComponentUnit unit;

    @Column(name = "usable_percent")
    BigDecimal usablePercent;

    protected ComponentEntry() {
    }

    ComponentEntry(RecipeInput.Component c) {
        this.ingredientId = c.ingredientId();
        this.baseRecipeId = c.baseRecipeId();
        this.quantity = c.quantity();
        this.unit = c.unit();
        this.usablePercent = c.usablePercent() == null || c.usablePercent().compareTo(new BigDecimal("100")) == 0
                ? null : c.usablePercent();
    }

    RecipeInput.Component toInput() {
        return new RecipeInput.Component(ingredientId, baseRecipeId, quantity, unit, usablePercent);
    }
}
