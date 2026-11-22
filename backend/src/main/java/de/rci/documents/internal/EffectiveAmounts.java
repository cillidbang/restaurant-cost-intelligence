package de.rci.documents.internal;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Effektiver Betrag je Warenposition (FR-PRC-2, ADR 0002/0007): gedruckter Betrag + verknüpfte Zeilenrabatte +
 * Anteil der Rechnungsrabatte desselben Steuersatzes, verteilt nach Betrag nach Zeilenrabatten, gerundet auf
 * 4 Nachkommastellen; ein Rundungsrest geht an die betragsgrößte Position. Gebühren, Pfand, Non-Food nicht umgelegt.
 */
final class EffectiveAmounts {

    record Line(long id, String kind, BigDecimal amount, BigDecimal taxRate, Long discountTargetId) {
    }

    private EffectiveAmounts() {
    }

    static Map<Long, BigDecimal> compute(List<Line> lines) {
        Map<Long, BigDecimal> effective = new HashMap<>();
        for (Line l : lines) {
            if ("GOODS".equals(l.kind()) && l.amount() != null) {
                effective.put(l.id(), l.amount());
            }
        }
        for (Line l : lines) {
            if ("DISCOUNT".equals(l.kind()) && l.discountTargetId() != null && l.amount() != null
                    && effective.containsKey(l.discountTargetId())) {
                effective.merge(l.discountTargetId(), l.amount(), BigDecimal::add);
            }
        }
        for (Line discount : lines) {
            if (!"DISCOUNT".equals(discount.kind()) || discount.discountTargetId() != null || discount.amount() == null) {
                continue;
            }
            List<Line> goods = lines.stream().filter(g -> effective.containsKey(g.id()))
                    .filter(g -> Objects.equals(rate(g.taxRate()), rate(discount.taxRate()))).toList();
            BigDecimal base = goods.stream().map(g -> effective.get(g.id())).reduce(BigDecimal.ZERO, BigDecimal::add);
            if (goods.isEmpty() || base.signum() == 0) {
                continue;
            }
            Map<Long, BigDecimal> shares = new HashMap<>();
            BigDecimal distributed = BigDecimal.ZERO;
            for (Line g : goods) {
                BigDecimal share = discount.amount().multiply(effective.get(g.id()), MathContext.DECIMAL64)
                        .divide(base, MathContext.DECIMAL64).setScale(4, RoundingMode.HALF_UP);
                shares.put(g.id(), share);
                distributed = distributed.add(share);
            }
            BigDecimal rest = discount.amount().subtract(distributed);
            if (rest.signum() != 0) {
                Line largest = new ArrayList<>(goods).stream()
                        .max(Comparator.comparing((Line g) -> effective.get(g.id()).abs())).orElseThrow();
                shares.merge(largest.id(), rest, BigDecimal::add);
            }
            shares.forEach((id, share) -> effective.merge(id, share, BigDecimal::add));
        }
        return effective;
    }

    private static BigDecimal rate(BigDecimal r) {
        return r == null ? null : r.stripTrailingZeros();
    }
}
