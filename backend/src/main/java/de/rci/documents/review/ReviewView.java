package de.rci.documents.review;

import de.rci.checks.Finding;
import de.rci.documents.DocumentSummary;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Alles, was die Prüfansicht braucht, in einer Antwort; jede Änderung liefert die neue Sicht zurück.
 * {@code revisionId} ist null, solange der Beleg nicht verarbeitet ist. {@code editable}: Prüfentwurf (DRAFT).
 */
public record ReviewView(DocumentSummary document, Long revisionId, Integer revisionNumber, boolean editable,
        Header header, List<Tax> taxBreakdown, List<Line> lines, List<Finding> findings, Counts counts,
        SupplierInfo supplier, Extraction extraction, boolean edited, Long duplicateOfDocumentId,
        String duplicateDecision, Long originDocumentId, List<OriginLine> originLines) {

    /** Warenposition der Ursprungsrechnung einer Gutschrift (zur Auswahl in der Prüfansicht). */
    @Schema(name = "ReviewOriginLine")
    public record OriginLine(long id, int position, String description) {
    }

    @Schema(name = "ReviewHeader")
    public record Header(String documentType, String supplierName, String supplierVatId, String supplierIban,
            String documentNumber, LocalDate documentDate, LocalDate deliveryDate, LocalDate dueDate,
            String paymentTerms, String currency, BigDecimal totalNet, BigDecimal totalTax, BigDecimal totalGross,
            String referencedDocumentNumber) {
    }

    @Schema(name = "ReviewTax")
    public record Tax(BigDecimal rate, BigDecimal net, BigDecimal tax) {
    }

    /**
     * Position mit berechneten Größen: Grundmenge in der Basiseinheit, effektiver Betrag, € je Basiseinheit.
     * {@code sourceBox}: „Seite;x0;y0;x1;y1;Seitenbreite;Seitenhöhe“ der Quellzeilen (null, wenn unbekannt).
     */
    @Schema(name = "ReviewLine")
    public record Line(long id, int position, String articleNumber, String description, BigDecimal quantity,
            String unit, BigDecimal packageCount, BigDecimal packageContent, String packageUnit,
            BigDecimal netUnitPrice, BigDecimal netTotalPrice, BigDecimal grossUnitPrice, BigDecimal grossTotalPrice,
            BigDecimal taxRate, boolean netDerived, String kind, Long ingredientId, String ingredientName,
            String assignmentSource, String newIngredientName, String newIngredientBaseUnit, Long discountTargetId,
            boolean discountTargetConfirmed, String creditKind, Long originLineItemId, Integer sourcePage,
            String sourceText, BigDecimal baseQuantity, String baseUnit, BigDecimal effectiveAmount,
            BigDecimal normalizedPrice, BigDecimal calculationPrice, String severity, String sourceBox) {
    }

    @Schema(name = "ReviewCounts")
    public record Counts(int blocking, int warnings, int unseenWarnings, int infos) {
    }

    /** Zugeordneter Supplier (oder null) und was der Beleg druckt. */
    @Schema(name = "ReviewSupplier")
    public record SupplierInfo(Long id, String name, List<String> knownIbans, boolean known) {
    }

    @Schema(name = "ReviewExtraction")
    public record Extraction(String sourceFormat, String model, List<String> notices) {
    }

    public boolean canApprove() {
        return editable && counts.blocking() == 0;
    }
}
