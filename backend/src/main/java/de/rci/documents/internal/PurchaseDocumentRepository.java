package de.rci.documents.internal;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

interface PurchaseDocumentRepository
        extends JpaRepository<PurchaseDocument, Long>, JpaSpecificationExecutor<PurchaseDocument> {

    Optional<PurchaseDocument> findByFileSha256(String fileSha256);

    @Query("""
            select d from PurchaseDocument d
            where d.supplierId = :supplierId and lower(d.documentNumber) = lower(:number) and d.id <> :ownId
              and d.status <> de.rci.documents.DocumentStatus.REJECTED
            order by d.id""")
    List<PurchaseDocument> sameNumber(long supplierId, String number, long ownId);

    @Query("""
            select d from PurchaseDocument d
            where d.supplierId = :supplierId and lower(d.documentNumber) = lower(:number)
              and d.status = de.rci.documents.DocumentStatus.APPROVED and d.documentType = 'INVOICE'
            order by d.id desc""")
    List<PurchaseDocument> approvedInvoice(long supplierId, String number);

    long countBySupplierIdAndStatusAndAutoApprovedFalse(long supplierId, de.rci.documents.DocumentStatus status);

    @Modifying
    @Query("update PurchaseDocument d set d.supplierId = :target where d.supplierId = :source")
    int moveSupplier(long source, long target);
}
