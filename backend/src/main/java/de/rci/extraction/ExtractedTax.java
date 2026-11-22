package de.rci.extraction;

/** Steueraufstellung je Satz, wie gedruckt; Beträge als Strings mit Punkt (Zwischenformat). */
public record ExtractedTax(String rate, String net, String tax) {
}
