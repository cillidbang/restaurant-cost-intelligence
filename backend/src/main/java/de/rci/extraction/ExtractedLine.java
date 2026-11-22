package de.rci.extraction;

import java.util.List;

/**
 * Eine Belegposition im Zwischenformat (FR-EXT-2): nur gedruckte Werte, Beträge und Mengen als Strings mit
 * Punkt, nicht Gedrucktes ist {@code null}. {@code kind} ist ein Vorschlag (GOODS, DEPOSIT, DEPOSIT_RETURN,
 * DISCOUNT, FEE, NON_FOOD), {@code discountTargetPosition} die Position, auf die sich ein Zeilenrabatt bezieht.
 */
public record ExtractedLine(int position, String articleNumber, String description, String quantity,
        String unit, String packageCount, String packageContent, String packageUnit, String netUnitPrice,
        String netTotalPrice, String grossUnitPrice, String grossTotalPrice, String taxRate, String kind,
        Integer discountTargetPosition, String creditKind, List<String> sourceLineIds, Integer sourcePage,
        String sourceText) {
}
