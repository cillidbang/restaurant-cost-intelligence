package de.rci.checks;

import static de.rci.checks.Severity.BLOCKING;
import static de.rci.checks.Severity.INFO;
import static de.rci.checks.Severity.WARNING;

/**
 * Befundcodes nach Spezifikation § 6.4. {@code resolvableBy} nennt die Bestätigung, die einen Befund auflöst
 * (null = nur durch Änderung der Daten).
 */
public enum FindingCode {
    LINE_TOTAL_MISMATCH(BLOCKING, AckKind.PRINTED_AMOUNT_VALID),
    SUM_MISMATCH(BLOCKING, null),
    TAX_ROUNDING_DEVIATION(WARNING, AckKind.WARNING_SEEN),
    TAX_MISMATCH(BLOCKING, null),
    GROSS_MISMATCH(BLOCKING, null),
    HEADER_MISSING(BLOCKING, null),
    DUPLICATE_INVOICE_NUMBER(BLOCKING, null),
    MULTIPLE_DOCUMENTS(BLOCKING, null),
    NO_INGREDIENT(BLOCKING, null),
    PACKAGE_CONTENT_MISSING(BLOCKING, null),
    CONVERSION_MISSING(BLOCKING, null),
    ORIGIN_MISSING(BLOCKING, null),
    ORIGIN_LINE_UNMATCHED(BLOCKING, null),
    LLM_PROPOSAL(WARNING, null),
    DISCOUNT_LINK_PROPOSED(WARNING, null),
    SOURCE_NOT_VERIFIED(WARNING, AckKind.WARNING_SEEN),
    PRICE_OUTLIER(WARNING, AckKind.PRICE_OK),
    IBAN_CHANGED(WARNING, AckKind.WARNING_SEEN),
    PROMPT_INJECTION_TEXT(WARNING, AckKind.WARNING_SEEN),
    NEW_SUPPLIER(INFO, null),
    INVOICE_DISCOUNT_DISTRIBUTED(INFO, null),
    HEADER_ONLY_XML(INFO, null),
    GROSS_ONLY_PRICES(INFO, null),
    EXTRACTION_UNAVAILABLE(INFO, null);

    /** Art der Bestätigung (Spezifikation § 5 Acknowledgement). */
    public enum AckKind {
        PRINTED_AMOUNT_VALID, PRICE_OK, WARNING_SEEN
    }

    private final Severity severity;
    private final AckKind resolvableBy;

    FindingCode(Severity severity, AckKind resolvableBy) {
        this.severity = severity;
        this.resolvableBy = resolvableBy;
    }

    public Severity severity() {
        return severity;
    }

    public AckKind resolvableBy() {
        return resolvableBy;
    }
}
