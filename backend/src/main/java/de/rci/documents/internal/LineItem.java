package de.rci.documents.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/** Belegposition (Glossar), so wie gedruckt, plus Zuordnung. */
@Entity
@Table(name = "line_item")
class LineItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "revision_id")
    DocumentRevision revision;

    @Column(nullable = false)
    int position;

    @Column(name = "article_number")
    String articleNumber;

    @Column(name = "raw_description")
    String description;

    BigDecimal quantity;

    @Column(name = "raw_unit")
    String unit;

    @Column(name = "package_count")
    BigDecimal packageCount;

    @Column(name = "package_content")
    BigDecimal packageContent;

    @Column(name = "package_unit")
    String packageUnit;

    @Column(name = "net_unit_price")
    BigDecimal netUnitPrice;

    @Column(name = "net_total_price")
    BigDecimal netTotalPrice;

    @Column(name = "gross_unit_price")
    BigDecimal grossUnitPrice;

    @Column(name = "gross_total_price")
    BigDecimal grossTotalPrice;

    @Column(name = "tax_rate")
    BigDecimal taxRate;

    @Column(name = "net_derived", nullable = false)
    boolean netDerived;

    @Column(nullable = false)
    String kind = "GOODS";

    @Column(name = "discount_target_id")
    Long discountTargetId;

    @Column(name = "discount_target_confirmed", nullable = false)
    boolean discountTargetConfirmed;

    @Column(name = "ingredient_id")
    Long ingredientId;

    @Column(name = "assignment_source")
    String assignmentSource;

    @Column(name = "new_ingredient_name")
    String newIngredientName;

    @Column(name = "new_ingredient_base_unit")
    String newIngredientBaseUnit;

    @Column(name = "credit_kind")
    String creditKind;

    @Column(name = "origin_line_item_id")
    Long originLineItemId;

    @Column(name = "source_line_ids")
    String sourceLineIds;

    @Column(name = "source_page")
    Integer sourcePage;

    @Column(name = "source_text")
    String sourceText;

    @Column(name = "source_verified", nullable = false)
    boolean sourceVerified = true;

    /** Lage der Quellzeilen, siehe {@link DraftFactory#box}. */
    @Column(name = "source_box")
    String sourceBox;

    LineItem copy(DocumentRevision target) {
        var c = new LineItem();
        c.revision = target;
        c.position = position;
        c.articleNumber = articleNumber;
        c.description = description;
        c.quantity = quantity;
        c.unit = unit;
        c.packageCount = packageCount;
        c.packageContent = packageContent;
        c.packageUnit = packageUnit;
        c.netUnitPrice = netUnitPrice;
        c.netTotalPrice = netTotalPrice;
        c.grossUnitPrice = grossUnitPrice;
        c.grossTotalPrice = grossTotalPrice;
        c.taxRate = taxRate;
        c.netDerived = netDerived;
        c.kind = kind;
        c.discountTargetConfirmed = discountTargetConfirmed;
        c.ingredientId = ingredientId;
        c.assignmentSource = assignmentSource;
        c.newIngredientName = newIngredientName;
        c.newIngredientBaseUnit = newIngredientBaseUnit;
        c.creditKind = creditKind;
        c.originLineItemId = originLineItemId;
        c.sourceLineIds = sourceLineIds;
        c.sourcePage = sourcePage;
        c.sourceText = sourceText;
        c.sourceVerified = sourceVerified;
        c.sourceBox = sourceBox;
        return c;
    }
}
