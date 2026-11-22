package de.rci.ingredients;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/** Schnittstelle des Moduls {@code ingredients}: Zutaten mit Basiseinheit und Umrechnungsregel. */
public interface Ingredients {

    IngredientView create(IngredientInput input);

    IngredientView update(long id, IngredientInput input);

    /** Löscht nur unbenutzte Zutaten (siehe {@link IngredientUsage}). */
    void delete(long id);

    IngredientView get(long id);

    Optional<IngredientView> findByName(String name);

    /** Alle Zutaten, nach Name sortiert; {@code text} filtert auf Namensbestandteil. */
    List<IngredientView> list(String text);

    /** Menge in der Basiseinheit der Zutat; leer, wenn die Umrechnungsregel fehlt. */
    Optional<BigDecimal> toBaseQuantity(long ingredientId, BigDecimal amount, MeasureUnit unit);
}
