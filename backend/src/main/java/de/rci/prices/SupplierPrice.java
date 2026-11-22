package de.rci.prices;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Letzter Preis einer Zutat bei einem Supplier (FR-PRC-5). */
public record SupplierPrice(long supplierId, BigDecimal lastPrice, LocalDate lastDate, BigDecimal windowAverage) {
}
