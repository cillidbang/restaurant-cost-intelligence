package de.rci.prices;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Eingabe für einen Preisdatensatz (FR-PRC-3): effektiver Betrag und Grundmenge einer Warenposition.
 * Retoure: beide negativ; Preisnachlass: Betrag negativ, Grundmenge 0.
 */
public record PurchaseRecord(long ingredientId, long supplierId, long lineItemId, long revisionId, long documentId,
        LocalDate priceDate, BigDecimal baseQuantity, BigDecimal effectiveAmount) {
}
