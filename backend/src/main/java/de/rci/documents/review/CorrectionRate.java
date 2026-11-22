package de.rci.documents.review;

/**
 * Wie oft ein Feld nach der Extraktion von Hand korrigiert wurde (FR-AUD-2): {@code corrections} Änderungen bei
 * {@code opportunities} extrahierten Positionen bzw. Belegen der Formatklasse.
 */
public record CorrectionRate(String sourceFormat, String field, long corrections, long opportunities, double rate) {
}
