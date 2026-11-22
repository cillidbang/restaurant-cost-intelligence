package de.rci.documents.internal;

import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Revision eines Belegs (ADR 0001); im Zustand DRAFT ist sie der Prüfentwurf. */
@Entity
@Table(name = "document_revision")
class DocumentRevision {

    enum State {
        DRAFT, APPROVED, SUPERSEDED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(name = "document_id", nullable = false)
    long documentId;

    @Column(nullable = false)
    int number;

    @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
    @Column(nullable = false)
    State state = State.DRAFT;

    @Column(name = "approved_at")
    Instant approvedAt;

    @Column(name = "approved_by")
    String approvedBy;

    @Column(name = "extraction_run_id")
    Long extractionRunId;

    @Column(name = "document_type")
    String documentType;

    @Column(name = "supplier_id")
    Long supplierId;

    @Column(name = "supplier_name")
    String supplierName;

    @Column(name = "supplier_vat_id")
    String supplierVatId;

    @Column(name = "supplier_iban")
    String supplierIban;

    @Column(name = "document_number")
    String documentNumber;

    @Column(name = "document_date")
    LocalDate documentDate;

    @Column(name = "delivery_date")
    LocalDate deliveryDate;

    @Column(name = "due_date")
    LocalDate dueDate;

    @Column(name = "payment_terms")
    String paymentTerms;

    String currency;

    @Column(name = "total_net")
    BigDecimal totalNet;

    @Column(name = "total_tax")
    BigDecimal totalTax;

    @Column(name = "total_gross")
    BigDecimal totalGross;

    @Column(name = "referenced_document_number")
    String referencedDocumentNumber;

    @Column(name = "multiple_documents", nullable = false)
    boolean multipleDocuments;

    @Column(name = "suspicious_instructions", nullable = false)
    boolean suspiciousInstructions;

    /** Hinweise der Extraktion, kommagetrennt (z. B. HEADER_ONLY_XML). */
    String notices;

    @Column(nullable = false)
    boolean edited;

    @Version
    long version;

    @ElementCollection
    @CollectionTable(name = "revision_tax", joinColumns = @JoinColumn(name = "revision_id"))
    @OrderColumn(name = "position")
    List<TaxEntry> taxes = new ArrayList<>();

    @OneToMany(mappedBy = "revision", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position")
    List<LineItem> lines = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "acknowledgement", joinColumns = @JoinColumn(name = "revision_id"))
    List<AckEntry> acknowledgements = new ArrayList<>();

    LineItem line(long lineId) {
        return lines.stream().filter(l -> l.id != null && l.id == lineId).findFirst()
                .orElseThrow(() -> new de.rci.shared.NotFoundException("Position " + lineId + " nicht gefunden"));
    }

    LocalDate priceDate() {
        return deliveryDate != null ? deliveryDate : documentDate;
    }
}
