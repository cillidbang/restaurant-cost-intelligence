package de.rci.recipes.internal;

import de.rci.recipes.DishInput;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;

@Entity
@Table(name = "dish")
class Dish {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(nullable = false)
    String name;

    @Column(name = "recipe_id", nullable = false)
    long recipeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    DishInput.Category category;

    @Column(name = "gross_price", nullable = false)
    BigDecimal grossPrice;

    @Column(name = "vat_rate", nullable = false)
    BigDecimal vatRate;

    @Column(name = "target_cost_ratio")
    BigDecimal targetCostRatio;

    @Version
    long version;
}
