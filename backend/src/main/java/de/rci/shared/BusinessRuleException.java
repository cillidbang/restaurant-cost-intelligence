package de.rci.shared;

/** Eine fachliche Regel verhindert die Aktion; wird als HTTP 409 mit lesbarer Meldung beantwortet. */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
