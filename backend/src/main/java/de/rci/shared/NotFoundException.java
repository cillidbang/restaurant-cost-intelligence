package de.rci.shared;

/** Ein angefragtes Objekt existiert nicht; wird als HTTP 404 beantwortet. */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
