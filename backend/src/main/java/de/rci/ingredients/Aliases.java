package de.rci.ingredients;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Aliase (FR-MAT-2/3): Schlüssel (Supplier, Artikelnummer), ohne Artikelnummer (Supplier, normalisierte Bezeichnung). */
public interface Aliases {

    Optional<AliasView> find(long supplierId, String articleNumber, String description);

    /** Legt den Alias an oder überschreibt ihn (bei der Freigabe, FR-DOC-6). */
    AliasView save(long supplierId, String articleNumber, String description, long ingredientId,
            PackageDefinition packageDefinition);

    List<AliasView> forIngredient(long ingredientId);

    void delete(long aliasId);

    /** Kleinschreibung, Leerzeichen und Satzzeichen vereinheitlicht. */
    static String normalizeDescription(String description) {
        if (description == null) {
            return "";
        }
        return Normalizer.normalize(description, Normalizer.Form.NFC).toLowerCase(Locale.GERMAN)
                .replace(',', '.')
                .replaceAll("[^\\p{L}\\p{N}.]+", " ").replaceAll("\\s+", " ").trim();
    }
}
