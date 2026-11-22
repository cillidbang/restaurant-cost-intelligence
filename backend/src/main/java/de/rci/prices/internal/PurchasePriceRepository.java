package de.rci.prices.internal;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface PurchasePriceRepository extends JpaRepository<PurchasePrice, Long> {

    boolean existsByRevisionId(long revisionId);

    List<PurchasePrice> findByRevisionId(long revisionId);

    long countByIngredientId(long ingredientId);

    @Modifying
    @Query("update PurchasePrice p set p.supplierId = :target where p.supplierId = :source")
    int moveSupplier(long source, long target);
}
