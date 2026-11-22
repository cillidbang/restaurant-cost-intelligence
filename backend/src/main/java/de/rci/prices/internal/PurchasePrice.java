package de.rci.prices.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "purchase_price")
class PurchasePrice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(name = "ingredient_id", nullable = false)
    long ingredientId;

    @Column(name = "supplier_id", nullable = false)
    long supplierId;

    @Column(name = "line_item_id", nullable = false)
    long lineItemId;

    @Column(name = "revision_id", nullable = false)
    long revisionId;

    @Column(name = "document_id", nullable = false)
    long documentId;

    @Column(name = "price_date", nullable = false)
    LocalDate priceDate;

    @Column(name = "base_quantity", nullable = false)
    BigDecimal baseQuantity;

    @Column(name = "effective_amount", nullable = false)
    BigDecimal effectiveAmount;

    @Column(name = "normalized_price")
    BigDecimal normalizedPrice;

    @Column(name = "superseded_at")
    Instant supersededAt;
}
