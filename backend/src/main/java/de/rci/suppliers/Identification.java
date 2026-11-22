package de.rci.suppliers;

/**
 * Ergebnis der Supplier-Erkennung (FR-MAT-1). {@code supplierId} ist null, wenn kein Supplier passt
 * ({@code NEW_SUPPLIER}); {@code ibanChanged} ist true, wenn ein bekannter Supplier eine unbekannte IBAN druckt.
 */
public record Identification(Long supplierId, MatchedBy matchedBy, boolean ibanChanged) {

    public enum MatchedBy {
        VAT_ID, IBAN, NAME, NONE
    }

    public static Identification none() {
        return new Identification(null, MatchedBy.NONE, false);
    }
}
