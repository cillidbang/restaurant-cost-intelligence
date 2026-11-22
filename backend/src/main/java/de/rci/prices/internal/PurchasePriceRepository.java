package de.rci.prices.internal;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface PurchasePriceRepository extends JpaRepository<PurchasePrice, Long> {

    boolean existsByRevisionId(long revisionId);

    List<PurchasePrice> findByRevisionId(long revisionId);

    long countByIngredientId(long ingredientId);

    @Query("""
            select p from PurchasePrice p
            where p.ingredientId in :ids and p.supersededAt is null and p.priceDate <= :to
            order by p.priceDate desc, p.id desc""")
    List<PurchasePrice> upTo(java.util.Collection<Long> ids, java.time.LocalDate to);

    List<PurchasePrice> findByIngredientIdOrderByPriceDateDescIdDesc(long ingredientId);

    java.util.Optional<PurchasePrice> findFirstByLineItemIdAndSupersededAtIsNull(long lineItemId);

    @Modifying
    @Query("update PurchasePrice p set p.supplierId = :target where p.supplierId = :source")
    int moveSupplier(long source, long target);
}
