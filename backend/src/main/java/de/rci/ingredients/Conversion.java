package de.rci.ingredients;

import de.rci.ingredients.MeasureUnit.Dimension;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Optional;

/**
 * Umrechnung einer Menge in die Basiseinheit einer Zutat (FR-PRC-1). Innerhalb einer Dimension fest
 * (g→kg, ml→l), zwischen Dimensionen nur über die Umrechnungsregel der Zutat (Dichte, Stückgewicht).
 * Ergebnis ungerundet ({@link MathContext#DECIMAL64}, ADR 0007); leer, wenn die Regel fehlt.
 */
public record Conversion(BaseUnit baseUnit, BigDecimal densityKgPerL, BigDecimal pieceWeightKg) {

    private static final MathContext MC = MathContext.DECIMAL64;

    public Optional<BigDecimal> toBase(BigDecimal amount, MeasureUnit unit) {
        BigDecimal main = amount.multiply(unit.factorToMain(), MC);
        Dimension from = unit.dimension();
        Dimension to = baseUnit.asMeasureUnit().dimension();
        if (from == to) {
            return Optional.of(main);
        }
        Optional<BigDecimal> kg = switch (from) {
            case MASS -> Optional.of(main);
            case VOLUME -> Optional.ofNullable(densityKgPerL).map(d -> main.multiply(d, MC));
            case COUNT -> Optional.ofNullable(pieceWeightKg).map(w -> main.multiply(w, MC));
        };
        return kg.flatMap(k -> switch (to) {
            case MASS -> Optional.of(k);
            case VOLUME -> Optional.ofNullable(densityKgPerL).map(d -> k.divide(d, MC));
            case COUNT -> Optional.ofNullable(pieceWeightKg).map(w -> k.divide(w, MC));
        });
    }

    /** Wie {@link #toBase}, aber mit der Skala der Mengenspalten (6 Nachkommastellen, HALF_UP). */
    public Optional<BigDecimal> toBaseScaled(BigDecimal amount, MeasureUnit unit) {
        return toBase(amount, unit).map(v -> v.setScale(6, RoundingMode.HALF_UP));
    }
}
