package de.rci.extraction;

import java.util.List;

/**
 * Seam zum Sprachmodell (NFR-ARC-3, ADR 0006). Zwei Adapter: Claude über das offizielle Java-SDK und ein
 * Aufzeichnungs-Adapter, der Antworten je Eingabe speichert bzw. wiedergibt (Golden-Tests offline).
 * Antworten sind schemagebunden (Structured Outputs); {@code type} beschreibt das Schema.
 */
public interface LlmClient {

    /** false, wenn kein Zugang konfiguriert ist – dann wird von Hand erfasst statt zu scheitern. */
    boolean available();

    <T> Response<T> complete(Request request, Class<T> type);

    /** {@code key} identifiziert die Eingabe eindeutig (Aufzeichnung); {@code promptVersion} wird gespeichert. */
    record Request(String key, String promptVersion, String system, List<Part> parts, long maxTokens) {
    }

    sealed interface Part permits Text, Pdf, Image {
    }

    record Text(String text) implements Part {
    }

    record Pdf(byte[] data) implements Part {
    }

    record Image(byte[] data, String mediaType) implements Part {
    }

    record Response<T>(T value, String rawJson, String model) {
    }
}
