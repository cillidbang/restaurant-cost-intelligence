package de.rci.checks;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/** Kopf des Prüfentwurfs, wie ihn {@code checks} braucht. {@code notices}: Hinweise der Extraktion. */
public record DraftHeader(String documentType, Long supplierId, String supplierName, String documentNumber,
        LocalDate documentDate, BigDecimal totalNet, BigDecimal totalTax, BigDecimal totalGross,
        List<TaxLine> taxBreakdown, Set<String> notices, boolean multipleDocumentsDetected,
        boolean suspiciousInstructions) {

    public record TaxLine(BigDecimal rate, BigDecimal net, BigDecimal tax) {
    }

    public boolean receipt() {
        return "RECEIPT".equals(documentType);
    }
}
