package de.rci.documents.review;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;

/**
 * Bearbeitbare Felder einer Position; ersetzt alle Felder. Wird {@code ingredientId} geändert, gilt die
 * Zuordnung als vom Benutzer bestätigt (Alias bei Freigabe).
 */
public record LineInput(String articleNumber, String description, BigDecimal quantity, String unit,
        BigDecimal packageCount, BigDecimal packageContent, @Pattern(regexp = "g|kg|ml|l|Stk") String packageUnit,
        BigDecimal netUnitPrice, BigDecimal netTotalPrice, BigDecimal grossUnitPrice, BigDecimal grossTotalPrice,
        BigDecimal taxRate, @NotNull @Pattern(regexp = "GOODS|DEPOSIT|DEPOSIT_RETURN|DISCOUNT|FEE|NON_FOOD") String kind,
        Long ingredientId, Long discountTargetId, Boolean discountTargetConfirmed,
        @Pattern(regexp = "RETURN|PRICE_REDUCTION") String creditKind, Long originLineItemId) {
}
