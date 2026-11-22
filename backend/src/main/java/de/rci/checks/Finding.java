package de.rci.checks;

/**
 * Ein Prüfbefund. {@code lineId}/{@code position} sind null bei Befunden zum ganzen Beleg.
 * {@code acknowledged}: bestätigt – bei Warnungen „gesehen“, bei {@code LINE_TOTAL_MISMATCH}/{@code PRICE_OUTLIER}
 * aufgelöst (dann zählt der Befund nicht mehr als offen).
 */
public record Finding(FindingCode code, Severity severity, Long lineId, Integer position, String message,
        boolean acknowledged) {

    /** Offen = sperrt (BLOCKING) bzw. ist noch nicht gesehen (WARNING). */
    public boolean open() {
        return severity != Severity.INFO && !acknowledged;
    }

    public boolean blocking() {
        return severity == Severity.BLOCKING && !acknowledged;
    }
}
