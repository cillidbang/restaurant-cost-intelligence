package de.rci.ingredients.internal;

import de.rci.ingredients.AliasView;
import de.rci.ingredients.MeasureUnit;
import de.rci.ingredients.PackageDefinition;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "ingredient_alias")
class IngredientAlias {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(name = "supplier_id", nullable = false)
    long supplierId;

    @Column(name = "article_number")
    String articleNumber;

    @Column(nullable = false)
    String description;

    @Column(name = "normalized_description", nullable = false)
    String normalizedDescription;

    @Column(name = "ingredient_id", nullable = false)
    long ingredientId;

    @Column(name = "package_count")
    BigDecimal packageCount;

    @Column(name = "package_content")
    BigDecimal packageContent;

    @Enumerated(EnumType.STRING)
    @Column(name = "package_unit")
    MeasureUnit packageUnit;

    AliasView view() {
        PackageDefinition pkg = packageContent == null || packageUnit == null ? null
                : new PackageDefinition(packageCount == null ? BigDecimal.ONE : packageCount, packageContent, packageUnit);
        return new AliasView(id, supplierId, articleNumber, description, ingredientId, pkg);
    }
}
