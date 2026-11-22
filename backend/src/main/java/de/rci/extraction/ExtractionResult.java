package de.rci.extraction;

import java.util.List;

/**
 * Ergebnis eines Extraktionslaufs. {@code document} ist null, wenn für das Format (noch) keine automatische
 * Extraktion möglich ist – dann wird der Beleg von Hand erfasst. {@code notices} sind Hinweise für die Prüfung
 * (z. B. {@code HEADER_ONLY_XML}, {@code EXTRACTION_UNAVAILABLE}). {@code sourceLines}: Textzeilen mit Lage;
 * {@code unverifiedPositions}: Positionen, deren Betrag oder Menge nicht in den Quellzeilen steht.
 */
public record ExtractionResult(SourceFormat format, ExtractedDocument document, String model, String promptVersion,
        String rawResponse, List<String> notices, List<SourceLine> sourceLines, java.util.Set<Integer> unverifiedPositions) {

    public ExtractionResult(SourceFormat format, ExtractedDocument document, String model, String promptVersion,
            String rawResponse, List<String> notices) {
        this(format, document, model, promptVersion, rawResponse, notices, List.of(), java.util.Set.of());
    }
}
