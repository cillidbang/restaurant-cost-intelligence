package de.rci.extraction;

/**
 * Eine Textzeile des Belegs mit Zeilen-ID ({@code p1:L007}) und Lage auf der Seite in PDF-Punkten
 * (Ursprung oben links), für Herkunft und Ausschnitt in der Prüfansicht (FR-EXT-3).
 */
public record SourceLine(String id, int page, String text, float x0, float y0, float x1, float y1, float pageWidth,
        float pageHeight) {
}
