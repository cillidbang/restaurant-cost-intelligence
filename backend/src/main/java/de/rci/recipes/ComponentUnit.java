package de.rci.recipes;

import de.rci.ingredients.MeasureUnit;
import java.util.Optional;

/** Einheit einer Rezeptmenge: Maßeinheit oder Portion (nur für Grundrezepte mit Ausbeute in Portionen). */
public enum ComponentUnit {
    G, KG, ML, L, PIECE, PORTION;

    public Optional<MeasureUnit> measureUnit() {
        return this == PORTION ? Optional.empty() : Optional.of(MeasureUnit.valueOf(name()));
    }
}
