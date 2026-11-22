package de.rci.documents;

/** Status eines Belegs (Ticket #6). „Prüfungsbedürftig“ oder „freigabebereit“ ergibt sich aus Prüfbefunden. */
public enum DocumentStatus {
    UPLOADED, PROCESSING, IN_REVIEW, APPROVED, REJECTED, FAILED
}
