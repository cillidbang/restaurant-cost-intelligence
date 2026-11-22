package de.rci.documents.internal;

import de.rci.documents.DocumentApproved;
import de.rci.ingredients.Aliases;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Verknüpft Gutschriften mit der Ursprungsrechnung (FR-DOC-11): freigegebene Rechnung desselben Suppliers mit der
 * referenzierten Nummer; je Gutschriftposition die Ursprungsposition über Artikelnummer, dann Bezeichnung.
 * Übernimmt Zutat und Gebinde der Ursprungsposition; Art „Retoure“, wenn die Extraktion nichts vorschlägt.
 */
@Component
class CreditNoteLinker {

    private final PurchaseDocumentRepository documents;
    private final DocumentRevisionRepository revisions;

    CreditNoteLinker(PurchaseDocumentRepository documents, DocumentRevisionRepository revisions) {
        this.documents = documents;
        this.revisions = revisions;
    }

    Optional<DocumentRevision> origin(DocumentRevision credit) {
        if (!"CREDIT_NOTE".equals(credit.documentType) || credit.supplierId == null
                || credit.referencedDocumentNumber == null) {
            return Optional.empty();
        }
        return documents.approvedInvoice(credit.supplierId, credit.referencedDocumentNumber).stream().findFirst()
                .flatMap(d -> revisions.findByDocumentIdOrderByNumberDesc(d.id).stream()
                        .filter(r -> r.state == DocumentRevision.State.APPROVED).findFirst());
    }

    /** Verknüpft offene Warenpositionen; liefert true, wenn sich etwas geändert hat. */
    boolean link(DocumentRevision credit) {
        Optional<DocumentRevision> origin = origin(credit);
        if (origin.isEmpty()) {
            return false;
        }
        List<LineItem> candidates = origin.get().lines.stream().filter(l -> "GOODS".equals(l.kind)).toList();
        boolean changed = false;
        for (LineItem l : credit.lines) {
            if (!"GOODS".equals(l.kind) || l.originLineItemId != null) {
                continue;
            }
            Optional<LineItem> match = candidates.stream()
                    .filter(o -> l.articleNumber != null && Objects.equals(l.articleNumber, o.articleNumber)).findFirst()
                    .or(() -> candidates.stream().filter(o -> Aliases.normalizeDescription(o.description)
                            .equals(Aliases.normalizeDescription(l.description))).findFirst());
            if (match.isPresent()) {
                LineItem o = match.get();
                l.originLineItemId = o.id;
                if (l.ingredientId == null) {
                    l.ingredientId = o.ingredientId;
                    l.assignmentSource = "ORIGIN";
                }
                if (l.packageContent == null && o.packageContent != null) {
                    l.packageCount = o.packageCount;
                    l.packageContent = o.packageContent;
                    l.packageUnit = o.packageUnit;
                }
                if (l.unit == null) {
                    l.unit = o.unit;
                }
                if (l.creditKind == null) {
                    l.creditKind = "RETURN";
                }
                changed = true;
            }
        }
        return changed;
    }

    /** Wird eine Rechnung freigegeben, werden wartende Gutschriften desselben Suppliers verknüpft. */
    @ApplicationModuleListener
    void on(DocumentApproved event) {
        if (!"INVOICE".equals(event.documentType()) || event.supplierId() == null) {
            return;
        }
        documents.findAll().stream()
                .filter(d -> "CREDIT_NOTE".equals(d.documentType) && Objects.equals(d.supplierId, event.supplierId()))
                .forEach(d -> revisions.findByDocumentIdAndState(d.id, DocumentRevision.State.DRAFT).ifPresent(rev -> {
                    if (link(rev)) {
                        revisions.save(rev);
                    }
                }));
    }
}
