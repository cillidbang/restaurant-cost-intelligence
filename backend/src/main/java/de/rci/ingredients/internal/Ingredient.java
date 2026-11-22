package de.rci.ingredients.internal;

import de.rci.ingredients.BaseUnit;
import de.rci.ingredients.IngredientView;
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
@Table(name = "ingredient")
class Ingredient {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(nullable = false)
    String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "base_unit", nullable = false)
    BaseUnit baseUnit;

    @Column(name = "density_kg_per_l")
    BigDecimal densityKgPerL;

    @Column(name = "piece_weight_kg")
    BigDecimal pieceWeightKg;

    @Version
    long version;

    IngredientView view(boolean locked) {
        return new IngredientView(id, name, baseUnit, densityKgPerL, pieceWeightKg, locked);
    }
}
