package de.rci.documents.internal;

import de.rci.audit.Actor;
import de.rci.audit.AuditLog;
import de.rci.documents.DocumentQuery;
import de.rci.documents.DocumentSummary;
import de.rci.documents.DocumentUploaded;
import de.rci.documents.Documents;
import de.rci.documents.UploadResult;
import de.rci.documents.UploadResult.Outcome;
import de.rci.files.FileStore;
import de.rci.files.StoredFile;
import de.rci.shared.NotFoundException;
import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class DocumentService implements Documents {

    private final PurchaseDocumentRepository documents;
    private final FileStore fileStore;
    private final AuditLog auditLog;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    DocumentService(PurchaseDocumentRepository documents, FileStore fileStore, AuditLog auditLog,
            ApplicationEventPublisher events, Clock clock) {
        this.documents = documents;
        this.fileStore = fileStore;
        this.auditLog = auditLog;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional
    public List<UploadResult> upload(List<Upload> files) {
        List<UploadResult> results = new ArrayList<>();
        for (Upload upload : files) {
            results.add(uploadOne(upload));
        }
        return results;
    }

    private UploadResult uploadOne(Upload upload) {
        String name = upload.fileName() == null ? "unbenannt" : upload.fileName();
        if (upload.content() == null || upload.content().length == 0) {
            return new UploadResult(name, Outcome.REJECTED, null, "Die Datei ist leer.");
        }
        var mediaType = MediaTypes.detect(upload.content());
        if (mediaType.isEmpty()) {
            return new UploadResult(name, Outcome.REJECTED, null,
                    "Dateityp nicht unterstützt. Erlaubt sind PDF, JPG, PNG und XML (ZUGFeRD/XRechnung).");
        }
        String sha = FileStore.sha256(upload.content());
        var existing = documents.findByFileSha256(sha);
        if (existing.isPresent()) {
            return new UploadResult(name, Outcome.DUPLICATE, existing.get().id,
                    "Diese Datei wurde bereits hochgeladen (Beleg " + existing.get().id + ").");
        }
        StoredFile file = fileStore.store(upload.content(), name, mediaType.get());
        var document = documents.save(new PurchaseDocument(sha, clock.instant()));
        auditLog.record("DOCUMENT_UPLOADED", "PurchaseDocument", document.id, null,
                Map.of("file", name, "sha256", sha, "mediaType", file.mediaType(), "size", file.size()),
                Actor.USER);
        events.publishEvent(new DocumentUploaded(document.id, sha));
        return new UploadResult(name, Outcome.CREATED, document.id, null);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DocumentSummary> find(DocumentQuery query) {
        return documents.findAll(specification(query), Sort.by(Sort.Direction.DESC, "uploadedAt", "id")).stream()
                .map(this::summary)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public DocumentSummary get(long id) {
        return summary(load(id));
    }

    @Override
    @Transactional(readOnly = true)
    public StoredFile file(long id) {
        String sha = load(id).fileSha256;
        return fileStore.find(sha).orElseThrow(() -> new NotFoundException("Datei zu Beleg " + id + " fehlt"));
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] content(long id) {
        return fileStore.read(load(id).fileSha256);
    }

    private PurchaseDocument load(long id) {
        return documents.findById(id).orElseThrow(() -> new NotFoundException("Beleg " + id + " nicht gefunden"));
    }

    private DocumentSummary summary(PurchaseDocument d) {
        StoredFile f = fileStore.find(d.fileSha256).orElse(null);
        return new DocumentSummary(d.id, d.fileSha256, f == null ? null : f.originalName(),
                f == null ? null : f.mediaType(), d.status, d.documentType, d.documentNumber, d.documentDate,
                d.supplierName, d.totalGross, d.uploadedAt, d.sourceFormat, d.progressStep, d.failureMessage,
                d.autoApproved);
    }

    private Specification<PurchaseDocument> specification(DocumentQuery q) {
        return (root, cq, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (q.statuses() != null && !q.statuses().isEmpty()) {
                p.add(root.get("status").in(q.statuses()));
            }
            if (q.text() != null && !q.text().isBlank()) {
                String like = "%" + q.text().toLowerCase(Locale.ROOT).trim() + "%";
                p.add(cb.or(cb.like(cb.lower(cb.coalesce(root.get("documentNumber"), "")), like),
                        cb.like(cb.lower(cb.coalesce(root.get("supplierName"), "")), like)));
            }
            ZoneId zone = clock.getZone();
            if (q.from() != null) {
                p.add(cb.or(cb.greaterThanOrEqualTo(root.get("documentDate"), q.from()),
                        cb.and(cb.isNull(root.get("documentDate")),
                                cb.greaterThanOrEqualTo(root.get("uploadedAt"), q.from().atStartOfDay(zone).toInstant()))));
            }
            if (q.to() != null) {
                p.add(cb.or(cb.lessThanOrEqualTo(root.get("documentDate"), q.to()),
                        cb.and(cb.isNull(root.get("documentDate")), cb.lessThan(root.get("uploadedAt"),
                                q.to().plusDays(1).atStartOfDay(zone).toInstant()))));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
    }
}
