package de.rci.ingredients.internal;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface IngredientAliasRepository extends JpaRepository<IngredientAlias, Long> {

    Optional<IngredientAlias> findBySupplierIdAndArticleNumber(long supplierId, String articleNumber);

    Optional<IngredientAlias> findFirstBySupplierIdAndArticleNumberIsNullAndNormalizedDescription(long supplierId,
            String normalizedDescription);

    Optional<IngredientAlias> findFirstBySupplierIdAndNormalizedDescription(long supplierId, String normalizedDescription);

    List<IngredientAlias> findByIngredientIdOrderByDescription(long ingredientId);

    List<IngredientAlias> findBySupplierId(long supplierId);

    long countByIngredientId(long ingredientId);

    @Modifying
    @Query("delete from IngredientAlias a where a.ingredientId = :ingredientId")
    void deleteByIngredientId(long ingredientId);
}
