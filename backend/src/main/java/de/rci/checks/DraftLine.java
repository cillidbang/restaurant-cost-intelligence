package de.rci.checks;

import java.math.BigDecimal;

/**
 * Belegposition des Prüfentwurfs mit den vom Modul {@code documents} vorberechneten Größen:
 * {@code packageMissing} (Gebinde ohne Inhalt), {@code conversionMissing} (Grundmenge nicht in die Basiseinheit
 * umrechenbar), {@code normalizedPrice} (€ je Basiseinheit, null wenn nicht berechenbar).
 */
public record DraftLine(long id, int position, String description, BigDecimal quantity, BigDecimal netUnitPrice,
        BigDecimal netTotalPrice, BigDecimal grossUnitPrice, BigDecimal grossTotalPrice, BigDecimal taxRate,
        String kind, Long ingredientId, String assignmentSource, String newIngredientName, boolean packageMissing,
        boolean conversionMissing, BigDecimal normalizedPrice, Long discountTargetId, boolean discountTargetConfirmed,
        boolean sourceVerified, String creditKind, Long originLineId) {

    public boolean goods() {
        return "GOODS".equals(kind);
    }
}
