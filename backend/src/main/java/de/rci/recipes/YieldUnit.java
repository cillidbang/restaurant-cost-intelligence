package de.rci.recipes;

import de.rci.ingredients.MeasureUnit;
import java.util.Optional;

/** Einheit der Ausbeute (Glossar): Menge in kg/l/Stück oder Portionen. */
public enum YieldUnit {
    KG, L, PIECE, PORTION;

    public Optional<MeasureUnit> measureUnit() {
        return switch (this) {
            case KG -> Optional.of(MeasureUnit.KG);
            case L -> Optional.of(MeasureUnit.L);
            case PIECE -> Optional.of(MeasureUnit.PIECE);
            case PORTION -> Optional.empty();
        };
    }
}
