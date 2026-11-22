package de.rci.documents.internal;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface DocumentRevisionRepository extends JpaRepository<DocumentRevision, Long> {

    Optional<DocumentRevision> findByDocumentIdAndState(long documentId, DocumentRevision.State state);

    List<DocumentRevision> findByDocumentIdOrderByNumberDesc(long documentId);

    @Query("select coalesce(max(r.number), 0) from DocumentRevision r where r.documentId = :documentId")
    int maxNumber(long documentId);

    @Query("select count(l) from LineItem l where l.ingredientId = :ingredientId")
    long countLinesWithIngredient(long ingredientId);

    @Modifying
    @Query("update DocumentRevision r set r.supplierId = :target where r.supplierId = :source")
    int moveSupplier(long source, long target);
}
