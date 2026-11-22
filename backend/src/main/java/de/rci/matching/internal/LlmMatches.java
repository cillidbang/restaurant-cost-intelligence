package de.rci.matching.internal;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import java.util.List;

/** Antwortschema der Zuordnung (Stufe B). */
record LlmMatches(List<Item> matches) {

    record Item(@JsonPropertyDescription("Positionsnummer aus der Anfrage") int position,
            @JsonPropertyDescription("id einer vorhandenen Zutat, sonst 0") long ingredientId,
            @JsonPropertyDescription("Vorschlag für eine neue Zutat, sonst leer") String newIngredientName,
            @JsonPropertyDescription("KG, L oder PIECE für die neue Zutat, sonst leer") String newIngredientBaseUnit) {
    }
}
