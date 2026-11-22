package de.rci.ingredients.internal;

import de.rci.ingredients.IngredientInput;
import de.rci.ingredients.IngredientView;
import de.rci.ingredients.Ingredients;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ingredients")
@Tag(name = "ingredients")
class IngredientController {

    private final Ingredients ingredients;

    IngredientController(Ingredients ingredients) {
        this.ingredients = ingredients;
    }

    @GetMapping
    List<IngredientView> listIngredients(@RequestParam(required = false) String q) {
        return ingredients.list(q);
    }

    @GetMapping("/{id}")
    IngredientView getIngredient(@PathVariable long id) {
        return ingredients.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    IngredientView createIngredient(@Valid @RequestBody IngredientInput input) {
        return ingredients.create(input);
    }

    @PutMapping("/{id}")
    IngredientView updateIngredient(@PathVariable long id, @Valid @RequestBody IngredientInput input) {
        return ingredients.update(id, input);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteIngredient(@PathVariable long id) {
        ingredients.delete(id);
    }
}
