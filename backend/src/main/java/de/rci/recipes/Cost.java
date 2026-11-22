package de.rci.recipes;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;

/**
 * Kalkulation eines Rezepts zum Stichtag (FR-RCP-3/6): {@code total} = Summe der Bestandteile; {@code complete} ist
 * false, wenn Preise oder Umrechnungen fehlen – dann ist {@code total} eine Teilsumme und {@code missing} nennt die Lücken.
 */
public record Cost(BigDecimal total, boolean complete, List<String> missing, List<String> stale,
        List<Line> components) {

    /** Kostenzeile eines Bestandteils; {@code unitPrice} je Basiseinheit bzw. Ausbeute-Einheit. */
    @Schema(name = "CostLine")
    public record Line(Long ingredientId, Long baseRecipeId, String name, BigDecimal quantity, ComponentUnit unit,
            BigDecimal usablePercent, BigDecimal purchaseQuantity, String purchaseUnit, BigDecimal unitPrice,
            BigDecimal cost, boolean stale, String problem) {
    }
}
