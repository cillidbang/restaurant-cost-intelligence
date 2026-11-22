package de.rci.ingredients;

import java.math.BigDecimal;

/**
 * Zutat mit Umrechnungsregel. {@code densityKgPerL}: Dichte für Gewicht ↔ Volumen,
 * {@code pieceWeightKg}: Stückgewicht für Stück ↔ Gewicht; jeweils null, wenn nicht festgelegt.
 */
public record IngredientView(long id, String name, BaseUnit baseUnit, BigDecimal densityKgPerL,
        BigDecimal pieceWeightKg, boolean baseUnitLocked) {

    public Conversion conversion() {
        return new Conversion(baseUnit, densityKgPerL, pieceWeightKg);
    }
}
