package de.rci.ingredients;

import java.util.Optional;

/**
 * Port: andere Module melden, ob und wie sie eine Zutat verwenden. Hält die Abhängigkeit in Richtung
 * {@code prices}/{@code recipes}/{@code documents} → {@code ingredients} (ADR 0005).
 */
public interface IngredientUsage {

    /** Grund, warum die Zutat nicht gelöscht werden darf, z. B. „in 3 Rezepten verwendet“; leer = unbenutzt. */
    Optional<String> usage(long ingredientId);

    /** true, wenn es Preisdatensätze gibt; dann ist die Basiseinheit fest (Ticket #7). */
    default boolean locksBaseUnit(long ingredientId) {
        return false;
    }
}
