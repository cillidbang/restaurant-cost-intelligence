package de.rci.documents.internal;

import de.rci.documents.DocumentStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "purchase_document")
class PurchaseDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(name = "file_sha256", nullable = false, unique = true)
    String fileSha256;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    DocumentStatus status;

    @Column(name = "document_type")
    String documentType;

    @Column(name = "document_number")
    String documentNumber;

    @Column(name = "document_date")
    LocalDate documentDate;

    @Column(name = "supplier_name")
    String supplierName;

    @Column(name = "total_gross")
    BigDecimal totalGross;

    @Column(name = "uploaded_at", nullable = false)
    Instant uploadedAt;

    @Column(name = "supplier_id")
    Long supplierId;

    @Column(name = "source_format")
    String sourceFormat;

    @Column(name = "progress_step")
    String progressStep;

    @Column(name = "failure_message")
    String failureMessage;

    @Column(name = "duplicate_decision")
    String duplicateDecision;

    @Column(name = "auto_approved", nullable = false)
    boolean autoApproved;

    @Column(name = "referenced_document_id")
    Long referencedDocumentId;

    @Version
    long version;

    protected PurchaseDocument() {
    }

    PurchaseDocument(String fileSha256, Instant uploadedAt) {
        this.fileSha256 = fileSha256;
        this.uploadedAt = uploadedAt;
        this.status = DocumentStatus.UPLOADED;
    }
}
