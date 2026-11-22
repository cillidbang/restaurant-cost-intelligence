package de.rci.ingredients.internal;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface IngredientRepository extends JpaRepository<Ingredient, Long> {

    @Query("select i from Ingredient i where lower(i.name) = lower(:name)")
    Optional<Ingredient> findByNameIgnoreCase(String name);

    @Query("select i from Ingredient i where lower(i.name) like lower(concat('%', :text, '%')) order by lower(i.name)")
    List<Ingredient> search(String text);
}
