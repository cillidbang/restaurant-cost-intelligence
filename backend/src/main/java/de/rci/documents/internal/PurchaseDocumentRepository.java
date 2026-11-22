package de.rci.documents.internal;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

interface PurchaseDocumentRepository
        extends JpaRepository<PurchaseDocument, Long>, JpaSpecificationExecutor<PurchaseDocument> {

    Optional<PurchaseDocument> findByFileSha256(String fileSha256);
}
