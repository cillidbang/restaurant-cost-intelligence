package de.rci.extraction;

import java.util.List;

/**
 * Versioniertes Zwischenformat aller Extraktionswege (Schema-Version {@link #SCHEMA_VERSION}, FR-EXT-2).
 * Enthält nur gedruckte Werte; abgeleitete Werte berechnet das Backend.
 */
public record ExtractedDocument(String documentType, String supplierName, String supplierVatId,
        String supplierIban, String documentNumber, String documentDate, String deliveryDate, String dueDate,
        String paymentTerms, String currency, String totalNet, String totalTax, String totalGross,
        List<ExtractedTax> taxBreakdown, String referencedDocumentNumber, List<ExtractedLine> lines,
        boolean multipleDocumentsDetected, List<String> suspiciousInstructions) {

    public static final String SCHEMA_VERSION = "1";
}
