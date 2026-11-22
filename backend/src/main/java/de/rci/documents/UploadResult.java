package de.rci.documents;

/**
 * Ergebnis je hochgeladener Datei. Bei {@code DUPLICATE} verweist {@code documentId} auf den vorhandenen Beleg
 * (FR-DOC-1, Befund DUPLICATE_FILE); bei {@code REJECTED} nennt {@code message} den Grund.
 */
public record UploadResult(String fileName, Outcome outcome, Long documentId, String message) {

    public enum Outcome {
        CREATED, DUPLICATE, REJECTED
    }
}
