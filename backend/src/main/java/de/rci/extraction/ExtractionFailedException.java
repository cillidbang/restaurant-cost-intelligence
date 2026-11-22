package de.rci.extraction;

/** Dauerhafter Fehler mit lesbarer Meldung (z. B. PDF beschädigt); keine Wiederholung. */
public class ExtractionFailedException extends RuntimeException {

    public ExtractionFailedException(String message, Throwable cause) {
        super(message, cause);
    }
}
