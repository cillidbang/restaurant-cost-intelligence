package de.rci.extraction;

/** Vorübergehender Fehler (Timeout, Rate-Limit, HTTP 5xx); die Verarbeitung wird wiederholt (FR-DOC-3). */
public class TransientExtractionException extends RuntimeException {

    public TransientExtractionException(String message, Throwable cause) {
        super(message, cause);
    }
}
