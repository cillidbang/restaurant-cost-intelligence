package de.rci.prices;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Kalkulationspreis einer Zutat zum Stichtag (FR-PRC-4): gewichteter Durchschnitt im Betrachtungszeitraum über
 * alle Supplier. {@code stale}: kein Einkauf im Zeitraum, es gilt der letzte bekannte Preis ({@code lastPriceDate}).
 */
public record CalculationPrice(long ingredientId, BigDecimal price, boolean stale, LocalDate lastPriceDate,
        BigDecimal lastPrice, BigDecimal previousWindowPrice, BigDecimal changePercent, int windowDays) {
}
