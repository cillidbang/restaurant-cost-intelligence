package de.rci.recipes.internal;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface RecipeRepository extends JpaRepository<Recipe, Long> {

    @Query("select r from Recipe r where lower(r.name) = lower(:name)")
    Optional<Recipe> findByNameIgnoreCase(String name);

    @Query("select r from Recipe r order by lower(r.name)")
    List<Recipe> findAllSorted();

    @Query(value = "select count(distinct v.recipe_id) from recipe_component c join recipe_version v on v.id = c.version_id where c.ingredient_id = :ingredientId", nativeQuery = true)
    long countRecipesWithIngredient(long ingredientId);

    @Query(value = """
            select distinct r.name from recipe_component c join recipe_version v on v.id = c.version_id
            join recipe r on r.id = v.recipe_id where c.base_recipe_id = :recipeId""", nativeQuery = true)
    List<String> namesUsing(long recipeId);
}

interface DishRepository extends JpaRepository<Dish, Long> {

    Optional<Dish> findByRecipeId(long recipeId);

    @Query("select d from Dish d where lower(d.name) = lower(:name)")
    Optional<Dish> findByNameIgnoreCase(String name);

    @Query("select d from Dish d order by lower(d.name)")
    List<Dish> findAllSorted();
}
