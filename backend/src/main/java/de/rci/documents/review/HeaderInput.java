package de.rci.documents.review;

import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Kopfdaten des Prüfentwurfs; ersetzt alle Kopffelder. */
public record HeaderInput(@Pattern(regexp = "INVOICE|CREDIT_NOTE|RECEIPT") String documentType, String supplierName,
        String supplierVatId, String supplierIban, String documentNumber, LocalDate documentDate,
        LocalDate deliveryDate, LocalDate dueDate, String paymentTerms, BigDecimal totalNet, BigDecimal totalTax,
        BigDecimal totalGross, String referencedDocumentNumber, List<ReviewView.Tax> taxBreakdown) {
}
