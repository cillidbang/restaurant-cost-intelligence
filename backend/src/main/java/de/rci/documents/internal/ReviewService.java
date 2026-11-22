package de.rci.documents.internal;

import de.rci.audit.Actor;
import de.rci.audit.AuditLog;
import de.rci.checks.CheckContext;
import de.rci.checks.Checks;
import de.rci.checks.DraftHeader;
import de.rci.checks.DraftLine;
import de.rci.checks.Finding;
import de.rci.checks.FindingCode;
import de.rci.checks.Severity;
import de.rci.documents.DocumentStatus;
import de.rci.documents.Documents;
import de.rci.documents.review.AckInput;
import de.rci.documents.review.ApproveInput;
import de.rci.documents.review.DuplicateDecisionInput;
import de.rci.documents.review.HeaderInput;
import de.rci.documents.review.LineInput;
import de.rci.documents.review.NewIngredientInput;
import de.rci.documents.review.Review;
import de.rci.documents.review.ReviewView;
import de.rci.documents.review.SupplierChoiceInput;
import de.rci.ingredients.Aliases;
import de.rci.ingredients.IngredientView;
import de.rci.ingredients.Ingredients;
import de.rci.ingredients.MeasureUnit;
import de.rci.ingredients.PackageDefinition;
import de.rci.matching.LineToMatch;
import de.rci.matching.Match;
import de.rci.matching.Matching;
import de.rci.prices.Prices;
import de.rci.prices.PurchaseRecord;
import de.rci.shared.BusinessRuleException;
import de.rci.shared.NotFoundException;
import de.rci.suppliers.SupplierInput;
import de.rci.suppliers.SupplierView;
import de.rci.suppliers.Suppliers;
import de.rci.suppliers.SuppliersMerged;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@Transactional
class ReviewService implements Review {

    private final PurchaseDocumentRepository documents;
    private final DocumentRevisionRepository revisions;
    private final Documents documentQueries;
    private final Ingredients ingredients;
    private final Aliases aliases;
    private final Suppliers suppliers;
    private final Matching matching;
    private final Prices prices;
    private final AuditLog auditLog;
    private final ProcessingScheduler scheduler;
    private final CreditNoteLinker creditNotes;
    private final org.springframework.context.ApplicationEventPublisher events;
    private final de.rci.shared.Settings settings;
    private final CorrectionRates correctionRates;
    private final Clock clock;

    ReviewService(PurchaseDocumentRepository documents, DocumentRevisionRepository revisions, Documents documentQueries,
            Ingredients ingredients, Aliases aliases, Suppliers suppliers, Matching matching, Prices prices,
            AuditLog auditLog, ProcessingScheduler scheduler, CreditNoteLinker creditNotes,
            org.springframework.context.ApplicationEventPublisher events,
            de.rci.shared.Settings settings, CorrectionRates correctionRates,
            Clock clock) {
        this.documents = documents;
        this.revisions = revisions;
        this.documentQueries = documentQueries;
        this.ingredients = ingredients;
        this.aliases = aliases;
        this.suppliers = suppliers;
        this.matching = matching;
        this.prices = prices;
        this.auditLog = auditLog;
        this.scheduler = scheduler;
        this.creditNotes = creditNotes;
        this.events = events;
        this.settings = settings;
        this.correctionRates = correctionRates;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ Sicht

    @Override
    @Transactional(readOnly = true)
    public ReviewView view(long documentId) {
        PurchaseDocument doc = doc(documentId);
        Optional<DocumentRevision> rev = revisions.findByDocumentIdAndState(documentId, DocumentRevision.State.DRAFT)
                .or(() -> revisions.findByDocumentIdOrderByNumberDesc(documentId).stream()
                        .filter(r -> r.state == DocumentRevision.State.APPROVED).findFirst());
        if (rev.isEmpty()) {
            return new ReviewView(documentQueries.get(documentId), null, null, false, null, List.of(), List.of(),
                    List.of(), new ReviewView.Counts(0, 0, 0, 0), null, null, false, null, doc.duplicateDecision, null,
                    List.of());
        }
        return assemble(doc, rev.get()).view;
    }

    private record Assembled(ReviewView view, List<Finding> findings, Map<Long, Metrics> metrics) {
    }

    private record Metrics(BigDecimal baseQuantity, String baseUnit, BigDecimal effective, BigDecimal normalized,
            boolean packageMissing, boolean conversionMissing) {
    }

    private Assembled assemble(PurchaseDocument doc, DocumentRevision rev) {
        Map<Long, IngredientView> ings = new HashMap<>();
        for (LineItem l : rev.lines) {
            if (l.ingredientId != null && !ings.containsKey(l.ingredientId)) {
                ings.put(l.ingredientId, ingredients.get(l.ingredientId));
            }
        }
        Map<Long, BigDecimal> effective = EffectiveAmounts.compute(rev.lines.stream()
                .map(l -> new EffectiveAmounts.Line(l.id, l.kind, l.netTotalPrice, l.taxRate, l.discountTargetId))
                .toList());
        Map<Long, Metrics> metrics = new HashMap<>();
        for (LineItem l : rev.lines) {
            metrics.put(l.id, metrics(l, ings.get(l.ingredientId), effective.get(l.id)));
        }
        Optional<SupplierView> supplier = rev.supplierId == null ? Optional.empty() : suppliers.find(rev.supplierId);
        Long duplicateOf = null;
        if (rev.supplierId != null && rev.documentNumber != null && !"NOT_DUPLICATE".equals(doc.duplicateDecision)) {
            duplicateOf = documents.sameNumber(rev.supplierId, rev.documentNumber, doc.id).stream().map(d -> d.id)
                    .findFirst().orElse(null);
        }
        boolean ibanChanged = supplier.isPresent() && rev.supplierIban != null && !supplier.get().ibans().isEmpty()
                && !supplier.get().ibans().contains(rev.supplierIban);
        Set<CheckContext.Acknowledgement> acks = rev.acknowledgements.stream()
                .map(a -> new CheckContext.Acknowledgement(FindingCode.valueOf(a.code), a.lineItemId))
                .collect(Collectors.toSet());
        java.time.LocalDate priceDate = rev.priceDate() != null ? rev.priceDate() : java.time.LocalDate.now(clock);
        Map<Long, de.rci.prices.CalculationPrice> calc = prices.calculationPrices(ings.keySet(), priceDate);
        Map<Long, BigDecimal> calcPrices = new HashMap<>();
        calc.forEach((k, c) -> calcPrices.put(k, c.price()));
        Optional<DocumentRevision> origin = creditNotes.origin(rev);
        boolean originMissing = "CREDIT_NOTE".equals(rev.documentType) && origin.isEmpty();
        var ctx = new CheckContext(rev.supplierId == null && rev.supplierName != null, ibanChanged, duplicateOf,
                calcPrices, settings.priceOutlierThreshold(), acks, originMissing);
        var header = new DraftHeader(rev.documentType, rev.supplierId, rev.supplierName, rev.documentNumber,
                rev.documentDate, rev.totalNet, rev.totalTax, rev.totalGross,
                rev.taxes.stream().map(t -> new DraftHeader.TaxLine(t.rate, t.net, t.tax)).toList(), notices(rev),
                rev.multipleDocuments, rev.suspiciousInstructions);
        List<DraftLine> draftLines = rev.lines.stream().map(l -> {
            Metrics m = metrics.get(l.id);
            return new DraftLine(l.id, l.position, l.description, l.quantity, l.netUnitPrice, l.netTotalPrice,
                    l.grossUnitPrice, l.grossTotalPrice, l.taxRate, l.kind, l.ingredientId, l.assignmentSource,
                    l.newIngredientName, m.packageMissing(), m.conversionMissing(), m.normalized(), l.discountTargetId,
                    l.discountTargetConfirmed, l.sourceVerified, l.creditKind, l.originLineItemId);
        }).toList();
        List<Finding> findings = Checks.check(header, draftLines, ctx);

        List<ReviewView.Line> lineViews = rev.lines.stream().map(l -> {
            Metrics m = metrics.get(l.id);
            IngredientView ing = ings.get(l.ingredientId);
            String severity = findings.stream().filter(f -> Objects.equals(f.lineId(), l.id) && f.open())
                    .map(Finding::severity).min(Enum::compareTo).map(Enum::name).orElse(null);
            return new ReviewView.Line(l.id, l.position, l.articleNumber, l.description, l.quantity, l.unit,
                    l.packageCount, l.packageContent, l.packageUnit, l.netUnitPrice, l.netTotalPrice, l.grossUnitPrice,
                    l.grossTotalPrice, l.taxRate, l.netDerived, l.kind, l.ingredientId, ing == null ? null : ing.name(),
                    l.assignmentSource, l.newIngredientName, l.newIngredientBaseUnit, l.discountTargetId,
                    l.discountTargetConfirmed, l.creditKind, l.originLineItemId, l.sourcePage, l.sourceText,
                    m.baseQuantity(), m.baseUnit(), m.effective(), m.normalized(),
                    l.ingredientId == null ? null : calcPrices.get(l.ingredientId), severity, l.sourceBox);
        }).toList();
        int blocking = (int) findings.stream().filter(Finding::blocking).count();
        int warnings = (int) findings.stream().filter(f -> f.severity() == Severity.WARNING).count();
        int unseen = (int) findings.stream().filter(f -> f.severity() == Severity.WARNING && !f.acknowledged()).count();
        int infos = (int) findings.stream().filter(f -> f.severity() == Severity.INFO).count();
        var view = new ReviewView(documentQueries.get(doc.id), rev.id, rev.number,
                rev.state == DocumentRevision.State.DRAFT && doc.status == DocumentStatus.IN_REVIEW,
                new ReviewView.Header(rev.documentType, rev.supplierName, rev.supplierVatId, rev.supplierIban,
                        rev.documentNumber, rev.documentDate, rev.deliveryDate, rev.dueDate, rev.paymentTerms,
                        rev.currency, rev.totalNet, rev.totalTax, rev.totalGross, rev.referencedDocumentNumber),
                rev.taxes.stream().map(t -> new ReviewView.Tax(t.rate, t.net, t.tax)).toList(), lineViews, findings,
                new ReviewView.Counts(blocking, warnings, unseen, infos),
                supplier.map(s -> new ReviewView.SupplierInfo(s.id(), s.name(), s.ibans(), true)).orElse(null),
                new ReviewView.Extraction(doc.sourceFormat, null, List.copyOf(notices(rev))), rev.edited, duplicateOf,
                doc.duplicateDecision, origin.map(o -> o.documentId).orElse(null),
                origin.map(o -> o.lines.stream().filter(x -> "GOODS".equals(x.kind))
                        .map(x -> new ReviewView.OriginLine(x.id, x.position, x.description)).toList()).orElse(List.of()));
        return new Assembled(view, findings, metrics);
    }

    private static Metrics metrics(LineItem l, IngredientView ing, BigDecimal effective) {
        if (!"GOODS".equals(l.kind)) {
            return new Metrics(null, null, null, null, false, false);
        }
        BigDecimal amount = null;
        MeasureUnit unit = null;
        if (l.quantity != null && l.packageContent != null && l.packageUnit != null) {
            unit = MeasureUnit.parse(l.packageUnit).orElse(null);
            BigDecimal count = l.packageCount == null ? BigDecimal.ONE : l.packageCount;
            amount = l.quantity.multiply(count).multiply(l.packageContent);
        } else if (l.quantity != null) {
            unit = MeasureUnit.parse(l.unit).orElse(null);
            amount = l.quantity;
        }
        boolean packageMissing = l.quantity != null && unit == null;
        if (ing == null || unit == null) {
            return new Metrics(null, null, effective, null, packageMissing, false);
        }
        Optional<BigDecimal> base = ing.conversion().toBase(amount, unit);
        if (base.isEmpty()) {
            return new Metrics(null, null, effective, null, false, true);
        }
        BigDecimal normalized = effective == null || base.get().signum() == 0 ? null
                : effective.divide(base.get(), MathContext.DECIMAL64);
        return new Metrics(base.get(), ing.baseUnit().name(), effective, normalized, false, false);
    }

    private static Set<String> notices(DocumentRevision rev) {
        return rev.notices == null || rev.notices.isBlank() ? Set.of() : Set.copyOf(Arrays.asList(rev.notices.split(",")));
    }

    // ------------------------------------------------------------------ Bearbeiten

    @Override
    public ReviewView updateHeader(long documentId, HeaderInput in) {
        Draft d = draft(documentId);
        Map<String, Object> before = header(d.rev);
        DocumentRevision r = d.rev;
        r.documentType = in.documentType() == null ? r.documentType : in.documentType();
        r.supplierName = blankToNull(in.supplierName());
        r.supplierVatId = blankToNull(in.supplierVatId());
        r.supplierIban = in.supplierIban() == null || in.supplierIban().isBlank() ? null
                : in.supplierIban().replaceAll("\\s+", "").toUpperCase();
        r.documentNumber = blankToNull(in.documentNumber());
        r.documentDate = in.documentDate();
        r.deliveryDate = in.deliveryDate();
        r.dueDate = in.dueDate();
        r.paymentTerms = blankToNull(in.paymentTerms());
        r.totalNet = in.totalNet();
        r.totalTax = in.totalTax();
        r.totalGross = in.totalGross();
        r.referencedDocumentNumber = blankToNull(in.referencedDocumentNumber());
        if (in.taxBreakdown() != null) {
            r.taxes.clear();
            in.taxBreakdown().stream().filter(t -> t.rate() != null && t.net() != null && t.tax() != null)
                    .forEach(t -> r.taxes.add(new TaxEntry(t.rate(), t.net(), t.tax())));
        }
        if (r.supplierId == null) {
            r.supplierId = suppliers.identify(r.supplierVatId, r.supplierIban, r.supplierName).supplierId();
            if (r.supplierId != null) {
                matchUnassigned(r);
            }
        }
        changed(d, "DRAFT_HEADER_CHANGED", null, before, header(r));
        return refreshed(d);
    }

    @Override
    public ReviewView addLine(long documentId, LineInput in) {
        Draft d = draft(documentId);
        var l = new LineItem();
        l.revision = d.rev;
        l.position = d.rev.lines.stream().mapToInt(x -> x.position).max().orElse(0) + 1;
        apply(l, in);
        d.rev.lines.add(l);
        revisions.saveAndFlush(d.rev);
        changed(d, "DRAFT_LINE_ADDED", l.id, null, line(l));
        return refreshed(d);
    }

    @Override
    public ReviewView updateLine(long documentId, long lineId, LineInput in) {
        Draft d = draft(documentId);
        LineItem l = d.rev.line(lineId);
        Map<String, Object> before = line(l);
        apply(l, in);
        changed(d, "DRAFT_LINE_CHANGED", lineId, before, line(l));
        return refreshed(d);
    }

    @Override
    public ReviewView deleteLine(long documentId, long lineId) {
        Draft d = draft(documentId);
        LineItem l = d.rev.line(lineId);
        Map<String, Object> before = line(l);
        d.rev.lines.remove(l);
        d.rev.lines.stream().filter(x -> Objects.equals(x.discountTargetId, lineId)).forEach(x -> {
            x.discountTargetId = null;
            x.discountTargetConfirmed = false;
        });
        d.rev.acknowledgements.removeIf(a -> Objects.equals(a.lineItemId, lineId));
        changed(d, "DRAFT_LINE_DELETED", lineId, before, null);
        return refreshed(d);
    }

    private void apply(LineItem l, LineInput in) {
        Long previousIngredient = l.ingredientId;
        l.articleNumber = blankToNull(in.articleNumber());
        l.description = blankToNull(in.description());
        l.quantity = in.quantity();
        l.unit = blankToNull(in.unit());
        l.packageCount = in.packageCount();
        l.packageContent = in.packageContent();
        l.packageUnit = DraftFactory.normalizeUnit(in.packageUnit());
        l.netUnitPrice = in.netUnitPrice();
        l.netTotalPrice = in.netTotalPrice();
        l.grossUnitPrice = in.grossUnitPrice();
        l.grossTotalPrice = in.grossTotalPrice();
        l.taxRate = in.taxRate();
        l.kind = in.kind();
        l.creditKind = in.creditKind();
        l.originLineItemId = in.originLineItemId();
        if (l.netDerived && in.grossTotalPrice() != null) {
            DraftFactory.deriveNet(l);
        }
        if ("DISCOUNT".equals(l.kind)) {
            boolean targetChanged = !Objects.equals(l.discountTargetId, in.discountTargetId());
            l.discountTargetId = in.discountTargetId();
            l.discountTargetConfirmed = l.discountTargetId != null
                    && (Boolean.TRUE.equals(in.discountTargetConfirmed()) || targetChanged);
        } else {
            l.discountTargetId = null;
            l.discountTargetConfirmed = false;
        }
        if (!"GOODS".equals(l.kind)) {
            l.ingredientId = null;
            l.assignmentSource = null;
            l.newIngredientName = null;
            l.newIngredientBaseUnit = null;
        } else if (in.ingredientId() != null && !in.ingredientId().equals(previousIngredient)) {
            ingredients.get(in.ingredientId());
            l.ingredientId = in.ingredientId();
            l.assignmentSource = "USER";
            l.newIngredientName = null;
            l.newIngredientBaseUnit = null;
        } else if (in.ingredientId() == null) {
            l.ingredientId = null;
            l.assignmentSource = null;
        } else if ("LLM_PROPOSAL".equals(l.assignmentSource)) {
            // gleiche Zutat erneut gesendet = Vorschlag bestätigt
            l.assignmentSource = "USER";
        }
        l.sourceVerified = true;
    }

    @Override
    public ReviewView acknowledge(long documentId, AckInput in) {
        Draft d = draft(documentId);
        FindingCode.AckKind kind = in.code().resolvableBy();
        if (kind == null) {
            throw new BusinessRuleException("Dieser Befund lässt sich nur durch Korrektur der Daten auflösen.");
        }
        if (in.lineId() != null) {
            d.rev.line(in.lineId());
        }
        boolean exists = d.rev.acknowledgements.stream()
                .anyMatch(a -> a.code.equals(in.code().name()) && Objects.equals(a.lineItemId, in.lineId()));
        if (!exists) {
            d.rev.acknowledgements.add(new AckEntry(in.code().name(), in.lineId(), kind.name(), clock.instant()));
            changed(d, "FINDING_ACKNOWLEDGED", in.lineId(), null, Map.of("code", in.code(), "kind", kind));
        }
        return refreshed(d);
    }

    @Override
    public ReviewView chooseSupplier(long documentId, SupplierChoiceInput choice) {
        Draft d = draft(documentId);
        Long before = d.rev.supplierId;
        long supplierId;
        if (choice.create()) {
            if (d.rev.supplierName == null) {
                throw new BusinessRuleException("Bitte zuerst den Supplier-Namen im Belegkopf eintragen.");
            }
            supplierId = suppliers.create(new SupplierInput(d.rev.supplierName, d.rev.supplierVatId, null,
                    d.rev.supplierIban == null ? List.of() : List.of(d.rev.supplierIban), null)).id();
        } else if (choice.supplierId() != null) {
            supplierId = suppliers.get(choice.supplierId()).id();
        } else {
            throw new BusinessRuleException("Bitte einen Supplier wählen oder anlegen.");
        }
        d.rev.supplierId = supplierId;
        matchUnassigned(d.rev);
        changed(d, "DRAFT_SUPPLIER_SET", null, before == null ? null : Map.of("supplierId", before),
                Map.of("supplierId", supplierId));
        return refreshed(d);
    }

    /** Ordnet Warenpositionen ohne Zutat über Aliase zu, sobald der Supplier feststeht. */
    private void matchUnassigned(DocumentRevision rev) {
        Map<Integer, LineItem> open = new LinkedHashMap<>();
        rev.lines.stream().filter(l -> "GOODS".equals(l.kind) && l.ingredientId == null).forEach(l -> open.put(l.position, l));
        if (open.isEmpty()) {
            return;
        }
        List<LineToMatch> lines = open.values().stream()
                .map(l -> new LineToMatch(l.position, l.articleNumber, l.description, l.unit)).toList();
        for (Match m : matching.aliasesOnly(rev.supplierId, lines)) {
            LineItem l = open.get(m.position());
            if (l != null && m.ingredientId() != null) {
                l.ingredientId = m.ingredientId();
                l.assignmentSource = m.source();
                if (m.packageDefinition() != null && l.packageContent == null) {
                    l.packageCount = m.packageDefinition().count();
                    l.packageContent = m.packageDefinition().content();
                    l.packageUnit = DraftFactory.unitLabel(m.packageDefinition().unit());
                }
            }
        }
    }

    @Override
    public ReviewView adoptIban(long documentId) {
        Draft d = draft(documentId);
        if (d.rev.supplierId == null || d.rev.supplierIban == null) {
            throw new BusinessRuleException("Kein Supplier oder keine IBAN auf dem Beleg.");
        }
        suppliers.addIban(d.rev.supplierId, d.rev.supplierIban);
        return refreshed(d);
    }

    @Override
    public ReviewView createIngredient(long documentId, NewIngredientInput in) {
        Draft d = draft(documentId);
        LineItem l = d.rev.line(in.lineId());
        Map<String, Object> before = line(l);
        IngredientView created = ingredients.create(in.ingredient());
        l.kind = "GOODS";
        l.ingredientId = created.id();
        l.assignmentSource = "USER";
        l.newIngredientName = null;
        l.newIngredientBaseUnit = null;
        changed(d, "DRAFT_LINE_CHANGED", l.id, before, line(l));
        return refreshed(d);
    }

    @Override
    public ReviewView decideDuplicate(long documentId, DuplicateDecisionInput in) {
        Draft d = draft(documentId);
        d.doc.duplicateDecision = in.decision();
        auditLog.record("DUPLICATE_DECIDED", "PurchaseDocument", documentId, null, Map.of("decision", in.decision()),
                Actor.USER);
        if ("DISCARD".equals(in.decision())) {
            return reject(documentId);
        }
        return refreshed(d);
    }

    @Override
    public ReviewView acceptProposals(long documentId) {
        Draft d = draft(documentId);
        int changed = 0;
        for (LineItem l : d.rev.lines) {
            if ("GOODS".equals(l.kind) && l.ingredientId != null && "LLM_PROPOSAL".equals(l.assignmentSource)) {
                l.assignmentSource = "USER";
                changed++;
            }
            if ("DISCOUNT".equals(l.kind) && l.discountTargetId != null && !l.discountTargetConfirmed) {
                l.discountTargetConfirmed = true;
                changed++;
            }
        }
        if (changed > 0) {
            auditLog.record("PROPOSALS_ACCEPTED", "PurchaseDocument", documentId, null, Map.of("count", changed),
                    Actor.USER);
        }
        return refreshed(d);
    }

    @Override
    @Transactional(readOnly = true)
    public List<de.rci.documents.review.InboxItem> inbox() {
        List<de.rci.documents.review.InboxItem> items = new ArrayList<>();
        for (PurchaseDocument doc : documents.findAll()) {
            if (doc.status == DocumentStatus.APPROVED || doc.status == DocumentStatus.REJECTED) {
                continue;
            }
            var draft = revisions.findByDocumentIdAndState(doc.id, DocumentRevision.State.DRAFT);
            if (doc.status == DocumentStatus.IN_REVIEW && draft.isPresent()) {
                var counts = assemble(doc, draft.get()).view.counts();
                items.add(new de.rci.documents.review.InboxItem(documentQueries.get(doc.id), counts.blocking(),
                        counts.unseenWarnings()));
            } else {
                items.add(new de.rci.documents.review.InboxItem(documentQueries.get(doc.id), 0, 0));
            }
        }
        items.sort(java.util.Comparator.comparingInt((de.rci.documents.review.InboxItem i) -> rank(i))
                .thenComparing(i -> i.document().uploadedAt()));
        return items;
    }

    /** 0 blockiert, 1 Warnungen, 2 freigabebereit, 3 Fehler, 4 in Verarbeitung. */
    private static int rank(de.rci.documents.review.InboxItem i) {
        return switch (i.document().status()) {
            case IN_REVIEW -> i.blocking() > 0 ? 0 : i.unseenWarnings() > 0 ? 1 : 2;
            case FAILED -> 3;
            default -> 4;
        };
    }

    // ------------------------------------------------------------------ Freigabe

    @Override
    public ReviewView approve(long documentId, ApproveInput in) {
        Draft d = draft(documentId);
        Assembled a = assemble(d.doc, d.rev);
        if (a.view.counts().blocking() > 0) {
            throw new BusinessRuleException("Freigabe gesperrt: " + a.view.counts().blocking()
                    + " blockierende Befunde sind offen.");
        }
        List<Finding> unseen = a.findings.stream().filter(f -> f.severity() == Severity.WARNING && !f.acknowledged())
                .toList();
        if (!unseen.isEmpty()) {
            if (in == null || !in.confirmUnseenWarnings()) {
                throw new BusinessRuleException(unseen.size() + " Warnungen nicht angesehen: " + unseen.stream()
                        .map(f -> f.message() + (f.position() == null ? "" : " (Pos. " + f.position() + ")"))
                        .collect(Collectors.joining("; ")));
            }
            for (Finding f : unseen) {
                d.rev.acknowledgements.add(new AckEntry(f.code().name(), f.lineId(), "WARNING_SEEN", clock.instant()));
            }
            auditLog.record("WARNINGS_SEEN_AT_APPROVAL", "PurchaseDocument", documentId, null,
                    unseen.stream().map(f -> f.code() + (f.position() == null ? "" : "@" + f.position())).toList(),
                    Actor.USER);
        }
        finishApproval(d, a, "USER");
        return view(documentId);
    }

    void finishApproval(Draft d, Assembled a, String approvedBy) {
        DocumentRevision rev = d.rev;
        latestApproved(d.doc.id).ifPresent(previous -> {
            previous.state = DocumentRevision.State.SUPERSEDED;
            prices.supersede(previous.id);
        });
        rev.state = DocumentRevision.State.APPROVED;
        rev.approvedAt = clock.instant();
        rev.approvedBy = approvedBy;
        d.doc.status = DocumentStatus.APPROVED;
        d.doc.autoApproved = "AUTO".equals(approvedBy);
        DraftFactory.syncSummary(d.doc, rev);
        suppliers.find(rev.supplierId).ifPresent(s -> {
            if (s.ibans().isEmpty() && rev.supplierIban != null) {
                suppliers.addIban(s.id(), rev.supplierIban);
            }
        });
        List<PurchaseRecord> records = new ArrayList<>();
        boolean credit = "CREDIT_NOTE".equals(rev.documentType);
        Optional<DocumentRevision> origin = credit ? creditNotes.origin(rev) : Optional.empty();
        for (LineItem l : rev.lines) {
            Metrics m = a.metrics.get(l.id);
            if (!credit && "GOODS".equals(l.kind) && l.ingredientId != null && m.baseQuantity() != null
                    && m.baseQuantity().signum() != 0 && m.effective() != null) {
                records.add(new PurchaseRecord(l.ingredientId, rev.supplierId, l.id, rev.id, d.doc.id, rev.priceDate(),
                        m.baseQuantity(), m.effective()));
            }
            if (credit && origin.isPresent() && "GOODS".equals(l.kind) && l.ingredientId != null
                    && l.originLineItemId != null && m.effective() != null) {
                records.add(creditRecord(l, m, rev, d.doc.id, origin.get()));
            }
            if ("GOODS".equals(l.kind) && l.ingredientId != null
                    && ("USER".equals(l.assignmentSource) || "LLM_PROPOSAL".equals(l.assignmentSource))) {
                PackageDefinition pkg = l.packageContent == null || l.packageUnit == null ? null
                        : new PackageDefinition(l.packageCount == null ? BigDecimal.ONE : l.packageCount,
                                l.packageContent, MeasureUnit.parse(l.packageUnit).orElseThrow());
                aliases.save(rev.supplierId, l.articleNumber, l.description, l.ingredientId, pkg);
            }
        }
        prices.record(rev.id, records);
        revisions.flush();
        events.publishEvent(new de.rci.documents.DocumentApproved(d.doc.id, rev.supplierId, rev.documentType,
                rev.documentNumber));
        auditLog.record("AUTO".equals(approvedBy) ? "DOCUMENT_AUTO_APPROVED" : "DOCUMENT_APPROVED", "PurchaseDocument",
                d.doc.id, null, Map.of("revision", rev.number, "priceRecords", records.size()),
                "AUTO".equals(approvedBy) ? Actor.SYSTEM : Actor.USER);
    }

    /**
     * Gutschrift (FR-PRC-3): Retoure mindert die Menge zum Preis der Ursprungsposition, Preisnachlass mindert den
     * Betrag bei Menge 0; beide mit dem Preisdatum der Ursprungsrechnung.
     */
    private PurchaseRecord creditRecord(LineItem l, Metrics m, DocumentRevision rev, long documentId,
            DocumentRevision origin) {
        if ("PRICE_REDUCTION".equals(l.creditKind) || m.baseQuantity() == null) {
            return new PurchaseRecord(l.ingredientId, rev.supplierId, l.id, rev.id, documentId, origin.priceDate(),
                    BigDecimal.ZERO, m.effective().abs().negate());
        }
        BigDecimal qty = m.baseQuantity().abs();
        BigDecimal amount = prices.normalizedPriceOfLine(l.originLineItemId)
                .map(p -> p.multiply(qty, MathContext.DECIMAL64)).orElse(m.effective().abs());
        return new PurchaseRecord(l.ingredientId, rev.supplierId, l.id, rev.id, documentId, origin.priceDate(),
                qty.negate(), amount.negate());
    }

    @Override
    public ReviewView reopen(long documentId) {
        PurchaseDocument doc = doc(documentId);
        if (doc.status != DocumentStatus.APPROVED) {
            throw new BusinessRuleException("Nur freigegebene Belege können wiedergeöffnet werden.");
        }
        DocumentRevision approved = latestApproved(documentId)
                .orElseThrow(() -> new BusinessRuleException("Keine freigegebene Revision gefunden."));
        var draft = new DocumentRevision();
        draft.documentId = documentId;
        draft.number = revisions.maxNumber(documentId) + 1;
        draft.extractionRunId = approved.extractionRunId;
        draft.documentType = approved.documentType;
        draft.supplierId = approved.supplierId;
        draft.supplierName = approved.supplierName;
        draft.supplierVatId = approved.supplierVatId;
        draft.supplierIban = approved.supplierIban;
        draft.documentNumber = approved.documentNumber;
        draft.documentDate = approved.documentDate;
        draft.deliveryDate = approved.deliveryDate;
        draft.dueDate = approved.dueDate;
        draft.paymentTerms = approved.paymentTerms;
        draft.currency = approved.currency;
        draft.totalNet = approved.totalNet;
        draft.totalTax = approved.totalTax;
        draft.totalGross = approved.totalGross;
        draft.referencedDocumentNumber = approved.referencedDocumentNumber;
        draft.notices = approved.notices;
        approved.taxes.forEach(t -> draft.taxes.add(new TaxEntry(t.rate, t.net, t.tax)));
        Map<Long, LineItem> copies = new HashMap<>();
        for (LineItem l : approved.lines) {
            LineItem c = l.copy(draft);
            draft.lines.add(c);
            copies.put(l.id, c);
        }
        revisions.saveAndFlush(draft);
        for (LineItem l : approved.lines) {
            if (l.discountTargetId != null && copies.containsKey(l.discountTargetId)) {
                copies.get(l.id).discountTargetId = copies.get(l.discountTargetId).id;
            }
        }
        // bestätigte Rechenfehler und gesehene Warnungen gelten in der Kopie weiter
        for (AckEntry a : approved.acknowledgements) {
            Long line = a.lineItemId == null ? null : copies.get(a.lineItemId) == null ? null : copies.get(a.lineItemId).id;
            if (a.lineItemId == null || line != null) {
                draft.acknowledgements.add(new AckEntry(a.code, line, a.kind, a.at));
            }
        }
        doc.status = DocumentStatus.IN_REVIEW;
        auditLog.record("DOCUMENT_REOPENED", "PurchaseDocument", documentId, Map.of("revision", approved.number),
                Map.of("revision", draft.number), Actor.USER);
        return view(documentId);
    }

    private Optional<DocumentRevision> latestApproved(long documentId) {
        return revisions.findByDocumentIdOrderByNumberDesc(documentId).stream()
                .filter(r -> r.state == DocumentRevision.State.APPROVED).findFirst();
    }

    @Override
    public boolean tryAutoApprove(long documentId) {
        if (!settings.autoApprovalEnabled()) {
            return false;
        }
        PurchaseDocument doc = doc(documentId);
        Optional<DocumentRevision> rev = revisions.findByDocumentIdAndState(documentId, DocumentRevision.State.DRAFT);
        if (doc.status != DocumentStatus.IN_REVIEW || rev.isEmpty()) {
            return false;
        }
        DocumentRevision r = rev.get();
        boolean format = "XML".equals(doc.sourceFormat) || "TEXT_PDF".equals(doc.sourceFormat);
        boolean knownSupplier = r.supplierId != null
                && documents.countBySupplierIdAndStatusAndAutoApprovedFalse(r.supplierId, DocumentStatus.APPROVED) > 0;
        List<LineItem> goods = r.lines.stream().filter(l -> "GOODS".equals(l.kind)).toList();
        boolean allAlias = !goods.isEmpty() && goods.stream().allMatch(l -> "ALIAS".equals(l.assignmentSource));
        if (!"INVOICE".equals(r.documentType) || !format || !knownSupplier || !allAlias || latestApproved(documentId).isPresent()) {
            return false;
        }
        Assembled a = assemble(doc, r);
        if (a.view.counts().blocking() > 0 || a.view.counts().warnings() > 0) {
            return false;
        }
        finishApproval(new Draft(doc, r), a, "AUTO");
        return true;
    }

    @Override
    @Transactional(readOnly = true)
    public List<de.rci.documents.review.CorrectionRate> correctionRates() {
        return correctionRates.compute();
    }

    @Override
    public ReviewView reject(long documentId) {
        PurchaseDocument doc = doc(documentId);
        if (doc.status == DocumentStatus.IN_REVIEW && latestApproved(documentId).isPresent()) {
            // Korrektur eines freigegebenen Belegs verwerfen: die freigegebene Revision bleibt gültig
            revisions.findByDocumentIdAndState(documentId, DocumentRevision.State.DRAFT).ifPresent(revisions::delete);
            doc.status = DocumentStatus.APPROVED;
            DraftFactory.syncSummary(doc, latestApproved(documentId).orElseThrow());
            auditLog.record("REVISION_DISCARDED", "PurchaseDocument", documentId, null, null, Actor.USER);
            return view(documentId);
        }
        if (doc.status != DocumentStatus.IN_REVIEW && doc.status != DocumentStatus.FAILED) {
            throw new BusinessRuleException("Nur Belege in Prüfung oder mit Fehler können abgelehnt werden.");
        }
        doc.status = DocumentStatus.REJECTED;
        doc.progressStep = null;
        auditLog.record("DOCUMENT_REJECTED", "PurchaseDocument", documentId, null, null, Actor.USER);
        return view(documentId);
    }

    @Override
    public ReviewView reprocess(long documentId) {
        PurchaseDocument doc = doc(documentId);
        if (doc.status != DocumentStatus.IN_REVIEW && doc.status != DocumentStatus.FAILED) {
            throw new BusinessRuleException("Nur Belege in Prüfung oder mit Fehler können neu verarbeitet werden.");
        }
        if (latestApproved(documentId).isPresent()) {
            throw new BusinessRuleException("Ein freigegebener Beleg wird über die Revision korrigiert, nicht neu verarbeitet.");
        }
        revisions.findByDocumentIdAndState(documentId, DocumentRevision.State.DRAFT).ifPresent(revisions::delete);
        doc.status = DocumentStatus.UPLOADED;
        doc.progressStep = "Wartet auf Verarbeitung …";
        doc.failureMessage = null;
        auditLog.record("DOCUMENT_REPROCESSED", "PurchaseDocument", documentId, null, null, Actor.USER);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                scheduler.schedule(documentId);
            }
        });
        return view(documentId);
    }

    // ------------------------------------------------------------------ Hilfen

    record Draft(PurchaseDocument doc, DocumentRevision rev) {
    }

    private Draft draft(long documentId) {
        PurchaseDocument doc = doc(documentId);
        if (doc.status != DocumentStatus.IN_REVIEW) {
            throw new BusinessRuleException("Der Beleg ist nicht in Prüfung.");
        }
        DocumentRevision rev = revisions.findByDocumentIdAndState(documentId, DocumentRevision.State.DRAFT)
                .orElseThrow(() -> new BusinessRuleException("Es gibt keinen Prüfentwurf."));
        return new Draft(doc, rev);
    }

    private PurchaseDocument doc(long id) {
        return documents.findById(id).orElseThrow(() -> new NotFoundException("Beleg " + id + " nicht gefunden"));
    }

    private ReviewView refreshed(Draft d) {
        d.rev.edited = true;
        creditNotes.link(d.rev);
        DraftFactory.syncSummary(d.doc, d.rev);
        revisions.flush();
        return assemble(d.doc, d.rev).view;
    }

    private void changed(Draft d, String action, Long lineId, Map<String, Object> before, Object after) {
        Object b = before;
        Object a = after;
        if (before != null && after instanceof Map<?, ?> am) {
            Map<String, Object> bd = new LinkedHashMap<>();
            Map<String, Object> ad = new LinkedHashMap<>();
            for (String k : before.keySet()) {
                if (!Objects.equals(before.get(k), am.get(k))) {
                    bd.put(k, before.get(k));
                    ad.put(k, am.get(k));
                }
            }
            if (bd.isEmpty()) {
                return;
            }
            b = bd;
            a = ad;
        }
        Map<String, Object> afterWithLine = new LinkedHashMap<>();
        if (lineId != null) {
            afterWithLine.put("lineId", lineId);
        }
        if (a instanceof Map<?, ?> m) {
            m.forEach((k, v) -> afterWithLine.put(String.valueOf(k), v));
        } else if (a != null) {
            afterWithLine.put("value", a);
        }
        auditLog.record(action, "PurchaseDocument", d.doc.id, b, afterWithLine.isEmpty() ? null : afterWithLine,
                Actor.USER);
    }

    private static Map<String, Object> header(DocumentRevision r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("documentType", r.documentType);
        m.put("supplierName", r.supplierName);
        m.put("supplierVatId", r.supplierVatId);
        m.put("supplierIban", r.supplierIban);
        m.put("documentNumber", r.documentNumber);
        m.put("documentDate", r.documentDate);
        m.put("deliveryDate", r.deliveryDate);
        m.put("dueDate", r.dueDate);
        m.put("paymentTerms", r.paymentTerms);
        m.put("totalNet", r.totalNet);
        m.put("totalTax", r.totalTax);
        m.put("totalGross", r.totalGross);
        m.put("referencedDocumentNumber", r.referencedDocumentNumber);
        m.put("taxes", r.taxes.stream().map(t -> t.rate + ":" + t.net + ":" + t.tax).toList());
        return m;
    }

    private static Map<String, Object> line(LineItem l) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("position", l.position);
        m.put("articleNumber", l.articleNumber);
        m.put("description", l.description);
        m.put("quantity", l.quantity);
        m.put("unit", l.unit);
        m.put("packageCount", l.packageCount);
        m.put("packageContent", l.packageContent);
        m.put("packageUnit", l.packageUnit);
        m.put("netUnitPrice", l.netUnitPrice);
        m.put("netTotalPrice", l.netTotalPrice);
        m.put("grossUnitPrice", l.grossUnitPrice);
        m.put("grossTotalPrice", l.grossTotalPrice);
        m.put("taxRate", l.taxRate);
        m.put("kind", l.kind);
        m.put("ingredientId", l.ingredientId);
        m.put("assignmentSource", l.assignmentSource);
        m.put("discountTargetId", l.discountTargetId);
        m.put("discountTargetConfirmed", l.discountTargetConfirmed);
        m.put("creditKind", l.creditKind);
        m.put("originLineItemId", l.originLineItemId);
        return m;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    // ------------------------------------------------------------------ Querbezüge

    @EventListener
    void on(SuppliersMerged event) {
        documents.moveSupplier(event.sourceId(), event.targetId());
        revisions.moveSupplier(event.sourceId(), event.targetId());
    }

}
