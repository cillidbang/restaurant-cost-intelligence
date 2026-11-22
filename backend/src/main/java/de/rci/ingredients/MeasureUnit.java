package de.rci.ingredients;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Optional;

/** Maßeinheit (Glossar): g, kg, ml, l oder Stück. Gebindebezeichnungen wie Kiste oder Sack sind keine Maßeinheiten. */
public enum MeasureUnit {
    G(Dimension.MASS, new BigDecimal("0.001")),
    KG(Dimension.MASS, BigDecimal.ONE),
    ML(Dimension.VOLUME, new BigDecimal("0.001")),
    L(Dimension.VOLUME, BigDecimal.ONE),
    PIECE(Dimension.COUNT, BigDecimal.ONE);

    public enum Dimension {
        MASS, VOLUME, COUNT
    }

    private final Dimension dimension;
    private final BigDecimal factorToMain;

    MeasureUnit(Dimension dimension, BigDecimal factorToMain) {
        this.dimension = dimension;
        this.factorToMain = factorToMain;
    }

    public Dimension dimension() {
        return dimension;
    }

    /** Faktor zur Haupteinheit der Dimension (kg, l, Stück). */
    public BigDecimal factorToMain() {
        return factorToMain;
    }

    /**
     * Liest eine gedruckte Einheit. Erkennt nur echte Maßeinheiten; „Bund“ zählt als 1 Stück (Ticket #7),
     * Gebindewörter (Kiste, Sack, Karton …) liefern leer.
     */
    public static Optional<MeasureUnit> parse(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String u = raw.trim().toLowerCase(Locale.ROOT).replace(".", "");
        return Optional.ofNullable(switch (u) {
            case "g", "gr", "gramm" -> G;
            case "kg", "kilo", "kilogramm" -> KG;
            case "ml", "milliliter" -> ML;
            case "l", "ltr", "liter", "lt" -> L;
            case "stk", "st", "stück", "stueck", "piece", "pcs", "bund", "bd", "bu" -> PIECE;
            default -> null;
        });
    }
}
