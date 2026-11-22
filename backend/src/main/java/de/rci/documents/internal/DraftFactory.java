package de.rci.documents.internal;

import static de.rci.documents.internal.Decimals.date;
import static de.rci.documents.internal.Decimals.dec;

import de.rci.audit.Actor;
import de.rci.audit.AuditLog;
import de.rci.documents.DocumentStatus;
import de.rci.extraction.ExtractedDocument;
import de.rci.extraction.ExtractedLine;
import de.rci.extraction.ExtractionResult;
import de.rci.files.StoredFile;
import de.rci.matching.LineToMatch;
import de.rci.matching.Match;
import de.rci.matching.Matching;
import de.rci.suppliers.Identification;
import de.rci.suppliers.Suppliers;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/** Baut aus einem Extraktionslauf den Prüfentwurf: Kopf, Positionen, Supplier-Erkennung, Alias-Zuordnung. */
@Component
class DraftFactory {

    static final Set<String> KINDS = Set.of("GOODS", "DEPOSIT", "DEPOSIT_RETURN", "DISCOUNT", "FEE", "NON_FOOD");

    private final PurchaseDocumentRepository documents;
    private final DocumentRevisionRepository revisions;
    private final ExtractionRunRepository runs;
    private final Suppliers suppliers;
    private final Matching matching;
    private final AuditLog auditLog;
    private final ObjectMapper json;
    private final CreditNoteLinker creditNotes;
    private final Clock clock;

    DraftFactory(PurchaseDocumentRepository documents, DocumentRevisionRepository revisions,
            ExtractionRunRepository runs, Suppliers suppliers, Matching matching, AuditLog auditLog,
            ObjectMapper json, CreditNoteLinker creditNotes, Clock clock) {
        this.documents = documents;
        this.revisions = revisions;
        this.runs = runs;
        this.suppliers = suppliers;
        this.matching = matching;
        this.auditLog = auditLog;
        this.json = json;
        this.creditNotes = creditNotes;
        this.clock = clock;
    }

    @Transactional
    void create(long documentId, StoredFile file, ExtractionResult result) {
        PurchaseDocument doc = documents.findById(documentId).orElseThrow();
        var run = new ExtractionRun();
        run.documentId = documentId;
        run.startedAt = clock.instant();
        run.finishedAt = clock.instant();
        run.sourceFormat = result.format().name();
        run.model = result.model();
        run.promptVersion = result.promptVersion();
        run.schemaVersion = ExtractedDocument.SCHEMA_VERSION;
        run.inputHash = file.sha256();
        run.rawResponse = result.rawResponse();
        run.result = result.document() == null ? null : json.writeValueAsString(result.document());
        run.notices = String.join(",", result.notices());
        run.sourceLines = result.sourceLines().isEmpty() ? null : json.writeValueAsString(result.sourceLines());
        runs.save(run);

        revisions.findByDocumentIdAndState(documentId, DocumentRevision.State.DRAFT).ifPresent(old -> {
            revisions.delete(old);
            revisions.flush();
        });
        var rev = new DocumentRevision();
        rev.documentId = documentId;
        rev.number = revisions.maxNumber(documentId) + 1;
        rev.extractionRunId = run.id;
        rev.notices = String.join(",", result.notices());
        ExtractedDocument d = result.document();
        if (d != null) {
            header(rev, d);
            lines(rev, d, result);
        } else {
            rev.documentType = "INVOICE";
            rev.currency = "EUR";
        }
        revisions.save(rev);
        revisions.flush();
        linkDiscounts(rev, d);
        creditNotes.link(rev);

        doc.sourceFormat = result.format().name();
        doc.status = DocumentStatus.IN_REVIEW;
        doc.progressStep = null;
        doc.failureMessage = null;
        syncSummary(doc, rev);
        auditLog.record("EXTRACTION_COMPLETED", "PurchaseDocument", documentId, null,
                Map.of("run", run.id, "format", run.sourceFormat, "model", String.valueOf(run.model),
                        "lines", rev.lines.size()),
                result.model() != null && result.model().startsWith("claude") ? Actor.LLM : Actor.SYSTEM);
    }

    static void syncSummary(PurchaseDocument doc, DocumentRevision rev) {
        doc.documentType = rev.documentType;
        doc.documentNumber = rev.documentNumber;
        doc.documentDate = rev.documentDate;
        doc.supplierName = rev.supplierName;
        doc.supplierId = rev.supplierId;
        doc.totalGross = rev.totalGross;
    }

    private void header(DocumentRevision rev, ExtractedDocument d) {
        rev.documentType = d.documentType() == null ? "INVOICE" : d.documentType();
        rev.supplierName = d.supplierName();
        rev.supplierVatId = d.supplierVatId();
        rev.supplierIban = d.supplierIban() == null ? null : d.supplierIban().replaceAll("\\s+", "");
        rev.documentNumber = d.documentNumber();
        rev.documentDate = date(d.documentDate());
        rev.deliveryDate = date(d.deliveryDate());
        rev.dueDate = date(d.dueDate());
        rev.paymentTerms = d.paymentTerms();
        rev.currency = d.currency() == null ? "EUR" : d.currency();
        rev.totalNet = dec(d.totalNet());
        rev.totalTax = dec(d.totalTax());
        rev.totalGross = dec(d.totalGross());
        rev.referencedDocumentNumber = d.referencedDocumentNumber();
        rev.multipleDocuments = d.multipleDocumentsDetected();
        rev.suspiciousInstructions = d.suspiciousInstructions() != null && !d.suspiciousInstructions().isEmpty();
        if (d.taxBreakdown() != null) {
            d.taxBreakdown().stream().filter(t -> dec(t.rate()) != null && dec(t.net()) != null && dec(t.tax()) != null)
                    .forEach(t -> rev.taxes.add(new TaxEntry(dec(t.rate()), dec(t.net()), dec(t.tax()))));
        }
        Identification id = suppliers.identify(rev.supplierVatId, rev.supplierIban, rev.supplierName);
        rev.supplierId = id.supplierId();
    }

    private void lines(DocumentRevision rev, ExtractedDocument d, ExtractionResult result) {
        boolean receipt = "RECEIPT".equals(rev.documentType);
        for (ExtractedLine e : d.lines()) {
            var l = new LineItem();
            l.revision = rev;
            l.position = e.position();
            l.articleNumber = e.articleNumber();
            l.description = e.description();
            l.quantity = dec(e.quantity());
            l.unit = e.unit();
            l.packageCount = dec(e.packageCount());
            l.packageContent = dec(e.packageContent());
            l.packageUnit = normalizeUnit(e.packageUnit());
            l.netUnitPrice = dec(e.netUnitPrice());
            l.netTotalPrice = dec(e.netTotalPrice());
            l.grossUnitPrice = dec(e.grossUnitPrice());
            l.grossTotalPrice = dec(e.grossTotalPrice());
            l.taxRate = dec(e.taxRate());
            l.kind = e.kind() != null && KINDS.contains(e.kind()) ? e.kind() : "GOODS";
            l.creditKind = e.creditKind();
            l.sourceLineIds = e.sourceLineIds() == null ? null : String.join(",", e.sourceLineIds());
            l.sourcePage = e.sourcePage();
            l.sourceText = e.sourceText();
            l.sourceVerified = !result.unverifiedPositions().contains(e.position());
            l.sourceBox = box(e.sourceLineIds(), result.sourceLines());
            if (receipt && l.netTotalPrice == null) {
                deriveNet(l);
            }
            rev.lines.add(l);
        }
        if (rev.supplierId != null) {
            List<LineToMatch> goods = rev.lines.stream().filter(l -> "GOODS".equals(l.kind))
                    .map(l -> new LineToMatch(l.position, l.articleNumber, l.description, l.unit)).toList();
            Map<Integer, LineItem> byPosition = new HashMap<>();
            rev.lines.forEach(l -> byPosition.put(l.position, l));
            for (Match m : matching.match(rev.supplierId, goods)) {
                LineItem l = byPosition.get(m.position());
                if (l == null) {
                    continue;
                }
                l.ingredientId = m.ingredientId();
                l.assignmentSource = m.ingredientId() == null ? null : m.source();
                l.newIngredientName = m.newIngredientName();
                l.newIngredientBaseUnit = m.newIngredientBaseUnit();
                if (m.packageDefinition() != null && l.packageContent == null) {
                    l.packageCount = m.packageDefinition().count();
                    l.packageContent = m.packageDefinition().content();
                    l.packageUnit = unitLabel(m.packageDefinition().unit());
                }
            }
        }
    }

    /** Kassenbon: Netto aus Brutto und Steuersatz, als abgeleitet markiert (FR-DOC-12). */
    static void deriveNet(LineItem l) {
        if (l.grossTotalPrice == null || l.taxRate == null) {
            return;
        }
        BigDecimal factor = BigDecimal.ONE.add(l.taxRate.movePointLeft(2));
        l.netTotalPrice = l.grossTotalPrice.divide(factor, MathContext.DECIMAL64).setScale(4, RoundingMode.HALF_UP);
        if (l.grossUnitPrice != null) {
            l.netUnitPrice = l.grossUnitPrice.divide(factor, MathContext.DECIMAL64).setScale(6, RoundingMode.HALF_UP);
        }
        l.netDerived = true;
    }

    private void linkDiscounts(DocumentRevision rev, ExtractedDocument d) {
        if (d == null) {
            return;
        }
        Map<Integer, LineItem> byPosition = new HashMap<>();
        rev.lines.forEach(l -> byPosition.put(l.position, l));
        for (ExtractedLine e : d.lines()) {
            if (e.discountTargetPosition() != null && byPosition.containsKey(e.discountTargetPosition())) {
                byPosition.get(e.position()).discountTargetId = byPosition.get(e.discountTargetPosition()).id;
            }
        }
    }

    /** Umschließendes Rechteck der Quellzeilen: „Seite;x0;y0;x1;y1;Seitenbreite;Seitenhöhe“ (PDF-Punkte). */
    static String box(List<String> ids, List<de.rci.extraction.SourceLine> lines) {
        if (ids == null || ids.isEmpty()) {
            return null;
        }
        var selected = lines.stream().filter(l -> ids.contains(l.id())).toList();
        if (selected.isEmpty()) {
            return null;
        }
        int page = selected.getFirst().page();
        var onPage = selected.stream().filter(l -> l.page() == page).toList();
        float x0 = (float) onPage.stream().mapToDouble(l -> l.x0()).min().orElse(0);
        float y0 = (float) onPage.stream().mapToDouble(l -> l.y0()).min().orElse(0);
        float x1 = (float) onPage.stream().mapToDouble(l -> l.x1()).max().orElse(0);
        float y1 = (float) onPage.stream().mapToDouble(l -> l.y1()).max().orElse(0);
        var first = onPage.getFirst();
        return String.format(java.util.Locale.ROOT, "%d;%.1f;%.1f;%.1f;%.1f;%.1f;%.1f", page, x0, y0, x1, y1,
                first.pageWidth(), first.pageHeight());
    }

    static String normalizeUnit(String unit) {
        if (unit == null) {
            return null;
        }
        return de.rci.ingredients.MeasureUnit.parse(unit).map(DraftFactory::unitLabel).orElse(null);
    }

    static String unitLabel(de.rci.ingredients.MeasureUnit u) {
        return switch (u) {
            case G -> "g";
            case KG -> "kg";
            case ML -> "ml";
            case L -> "l";
            case PIECE -> "Stk";
        };
    }
}
