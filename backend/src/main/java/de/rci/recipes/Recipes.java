package de.rci.recipes;

import java.util.List;

/** Schnittstelle des Moduls {@code recipes}: Rezepte, Grundrezepte, Gerichte und ihre Kalkulation (Spezifikation § 8). */
public interface Recipes {

    List<RecipeView> listRecipes();

    RecipeView recipe(long id);

    RecipeView createRecipe(RecipeInput input);

    /** Neue unveränderliche Version (FR-RCP-2). */
    RecipeView updateRecipe(long id, RecipeInput input);

    void deleteRecipe(long id);

    List<RecipeVersionView> versions(long id);

    List<DishView> listDishes();

    DishView dish(long id);

    DishView createDish(DishInput input);

    DishView updateDish(long id, DishInput input);

    void deleteDish(long id);
}
