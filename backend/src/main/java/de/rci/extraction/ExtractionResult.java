package de.rci.extraction;

import java.util.List;

/**
 * Ergebnis eines Extraktionslaufs. {@code document} ist null, wenn für das Format (noch) keine automatische
 * Extraktion möglich ist – dann wird der Beleg von Hand erfasst. {@code notices} sind Hinweise für die Prüfung
 * (z. B. {@code HEADER_ONLY_XML}, {@code EXTRACTION_UNAVAILABLE}).
 */
public record ExtractionResult(SourceFormat format, ExtractedDocument document, String model, String promptVersion,
        String rawResponse, List<String> notices) {
}
