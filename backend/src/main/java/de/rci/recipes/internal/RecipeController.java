package de.rci.recipes.internal;

import de.rci.recipes.DishInput;
import de.rci.recipes.DishView;
import de.rci.recipes.RecipeInput;
import de.rci.recipes.RecipeVersionView;
import de.rci.recipes.RecipeView;
import de.rci.recipes.Recipes;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "recipes")
class RecipeController {

    private final Recipes recipes;

    RecipeController(Recipes recipes) {
        this.recipes = recipes;
    }

    @GetMapping("/api/recipes")
    List<RecipeView> listRecipes() {
        return recipes.listRecipes();
    }

    @GetMapping("/api/recipes/{id}")
    RecipeView getRecipe(@PathVariable long id) {
        return recipes.recipe(id);
    }

    @GetMapping("/api/recipes/{id}/versions")
    List<RecipeVersionView> listRecipeVersions(@PathVariable long id) {
        return recipes.versions(id);
    }

    @PostMapping("/api/recipes")
    @ResponseStatus(HttpStatus.CREATED)
    RecipeView createRecipe(@Valid @RequestBody RecipeInput input) {
        return recipes.createRecipe(input);
    }

    @PutMapping("/api/recipes/{id}")
    RecipeView updateRecipe(@PathVariable long id, @Valid @RequestBody RecipeInput input) {
        return recipes.updateRecipe(id, input);
    }

    @DeleteMapping("/api/recipes/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteRecipe(@PathVariable long id) {
        recipes.deleteRecipe(id);
    }

    @GetMapping("/api/dishes")
    List<DishView> listDishes() {
        return recipes.listDishes();
    }

    @GetMapping("/api/dishes/{id}")
    DishView getDish(@PathVariable long id) {
        return recipes.dish(id);
    }

    @PostMapping("/api/dishes")
    @ResponseStatus(HttpStatus.CREATED)
    DishView createDish(@Valid @RequestBody DishInput input) {
        return recipes.createDish(input);
    }

    @PutMapping("/api/dishes/{id}")
    DishView updateDish(@PathVariable long id, @Valid @RequestBody DishInput input) {
        return recipes.updateDish(id, input);
    }

    @DeleteMapping("/api/dishes/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteDish(@PathVariable long id) {
        recipes.deleteDish(id);
    }
}
