package de.rci.documents.review;

/** Schnittstelle der Prüfung und Freigabe (Spezifikation § 6.1, § 9.2). Alle Änderungen liefern die neue Sicht. */
public interface Review {

    ReviewView view(long documentId);

    ReviewView updateHeader(long documentId, HeaderInput input);

    ReviewView addLine(long documentId, LineInput input);

    ReviewView updateLine(long documentId, long lineId, LineInput input);

    ReviewView deleteLine(long documentId, long lineId);

    ReviewView acknowledge(long documentId, AckInput input);

    ReviewView chooseSupplier(long documentId, SupplierChoiceInput choice);

    /** Übernimmt die gedruckte IBAN in die Stammdaten des Suppliers (löst IBAN_CHANGED). */
    ReviewView adoptIban(long documentId);

    ReviewView createIngredient(long documentId, NewIngredientInput input);

    ReviewView decideDuplicate(long documentId, DuplicateDecisionInput input);

    /** Bestätigt alle LLM-Zuordnungen und Rabattverknüpfungen; nie neue Zutaten oder blockierende Befunde (FR-UI-6). */
    ReviewView acceptProposals(long documentId);

    /** Eingang (FR-UI-1): offene Belege, zuerst blockierte, dann mit Warnungen, dann freigabebereite; je ältester zuerst. */
    java.util.List<InboxItem> inbox();

    ReviewView approve(long documentId, ApproveInput input);

    /** Korrektur nach Freigabe (FR-DOC-8, ADR 0001): neue Revision als Prüfentwurf. */
    ReviewView reopen(long documentId);

    /**
     * Auto-Freigabe (FR-DOC-9) direkt nach der Verarbeitung, wenn der Schalter an ist und alle Bedingungen gelten.
     * Liefert true, wenn freigegeben wurde.
     */
    boolean tryAutoApprove(long documentId);

    /** Korrekturquote je Feld und Formatklasse aus dem Änderungsprotokoll (FR-AUD-2). */
    java.util.List<CorrectionRate> correctionRates();

    ReviewView reject(long documentId);

    ReviewView reprocess(long documentId);
}
