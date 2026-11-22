package de.rci.documents.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Rabattverteilung nach ADR 0002/0007 mit den Zahlen aus Korpus 12. */
class EffectiveAmountsTests {

    static BigDecimal d(String v) {
        return new BigDecimal(v);
    }

    static final List<EffectiveAmounts.Line> CORPUS_12 = List.of(
            new EffectiveAmounts.Line(1, "GOODS", d("43.00"), d("7"), null),
            new EffectiveAmounts.Line(2, "GOODS", d("51.20"), d("7"), null),
            new EffectiveAmounts.Line(3, "DISCOUNT", d("-5.12"), d("7"), 2L),
            new EffectiveAmounts.Line(4, "GOODS", d("47.60"), d("7"), null),
            new EffectiveAmounts.Line(5, "GOODS", d("38.40"), d("19"), null),
            new EffectiveAmounts.Line(6, "NON_FOOD", d("37.80"), d("19"), null),
            new EffectiveAmounts.Line(7, "DISCOUNT", d("-4.25"), d("7"), null),
            new EffectiveAmounts.Line(8, "DISCOUNT", d("-1.15"), d("19"), null));

    @Test
    void lineDiscountGoesToItsLineAndInvoiceDiscountIsSharedPerTaxRate() {
        var e = EffectiveAmounts.compute(CORPUS_12);

        // 7 %: Basis 43,00 + 46,08 + 47,60 = 136,68; Rabatt −4,25 anteilig
        assertThat(e.get(1L)).isEqualByComparingTo("41.6629");
        assertThat(e.get(2L)).isEqualByComparingTo("44.6472");
        assertThat(e.get(4L)).isEqualByComparingTo("46.1199");
        // 19 %: nur Ware (Ayran), Non-Food bekommt nichts ab
        assertThat(e.get(5L)).isEqualByComparingTo("37.25");
        assertThat(e).doesNotContainKey(6L);
    }

    @Test
    void sharesAddUpExactlyToThePrintedDiscount() {
        var e = EffectiveAmounts.compute(CORPUS_12);
        BigDecimal goods7 = e.get(1L).add(e.get(2L)).add(e.get(4L));
        assertThat(goods7).isEqualByComparingTo(d("43.00").add(d("51.20")).add(d("-5.12")).add(d("47.60")).add(d("-4.25")));
    }

    @Test
    void roundingRestGoesToLargestLine() {
        var lines = List.of(new EffectiveAmounts.Line(1, "GOODS", d("10"), d("7"), null),
                new EffectiveAmounts.Line(2, "GOODS", d("10"), d("7"), null),
                new EffectiveAmounts.Line(3, "GOODS", d("10"), d("7"), null),
                new EffectiveAmounts.Line(4, "DISCOUNT", d("-1"), d("7"), null));
        var e = EffectiveAmounts.compute(lines);
        assertThat(e.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add)).isEqualByComparingTo("29");
    }
}
