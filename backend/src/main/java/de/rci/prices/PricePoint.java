package de.rci.prices;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Ein Preisdatensatz für die Historie (FR-PRC-6). {@code normalizedPrice} ist null bei Preisnachlässen. */
public record PricePoint(long id, LocalDate priceDate, long supplierId, long documentId, BigDecimal baseQuantity,
        BigDecimal effectiveAmount, BigDecimal normalizedPrice, boolean superseded) {
}
