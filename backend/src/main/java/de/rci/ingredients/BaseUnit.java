package de.rci.ingredients;

/** Basiseinheit einer Zutat (Glossar): die eine Maßeinheit, in der sie geführt und bepreist wird. */
public enum BaseUnit {
    KG, L, PIECE;

    public MeasureUnit asMeasureUnit() {
        return switch (this) {
            case KG -> MeasureUnit.KG;
            case L -> MeasureUnit.L;
            case PIECE -> MeasureUnit.PIECE;
        };
    }
}
