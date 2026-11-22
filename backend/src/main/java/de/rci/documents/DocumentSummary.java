package de.rci.documents;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Belegzeile für Listen; Kopfdaten sind null, solange der Beleg nicht verarbeitet ist. */
public record DocumentSummary(long id, String fileSha256, String originalName, String mediaType,
        DocumentStatus status, String documentType, String documentNumber, LocalDate documentDate,
        String supplierName, BigDecimal totalGross, Instant uploadedAt, String sourceFormat, String progressStep,
        String failureMessage, boolean autoApproved) {
}
