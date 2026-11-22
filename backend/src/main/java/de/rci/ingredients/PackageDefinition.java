package de.rci.ingredients;

import java.math.BigDecimal;

/** Gebinde (Glossar): Anzahl × Inhalt × Maßeinheit je abgerechneter Einheit, z. B. Kasten = 20 × 0,5 l. */
public record PackageDefinition(BigDecimal count, BigDecimal content, MeasureUnit unit) {
}
