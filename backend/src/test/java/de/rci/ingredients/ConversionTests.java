package de.rci.ingredients;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** Einheitenfälle aus Korpus 20 und Ticket #7. */
class ConversionTests {

    static BigDecimal d(String v) {
        return new BigDecimal(v);
    }

    @Test
    void sameDimensionNeedsNoRule() {
        var kg = new Conversion(BaseUnit.KG, null, null);
        assertThat(kg.toBase(d("25"), MeasureUnit.KG)).contains(d("25"));
        assertThat(kg.toBase(d("680"), MeasureUnit.G)).hasValueSatisfying(v -> assertThat(v).isEqualByComparingTo("0.68"));
        assertThat(new Conversion(BaseUnit.L, null, null).toBase(d("250"), MeasureUnit.ML))
                .hasValueSatisfying(v -> assertThat(v).isEqualByComparingTo("0.25"));
        assertThat(new Conversion(BaseUnit.PIECE, null, null).toBase(d("180"), MeasureUnit.PIECE)).contains(d("180"));
    }

    @Test
    void crossDimensionUsesIngredientRule() {
        var oilInKg = new Conversion(BaseUnit.KG, d("0.92"), null);
        assertThat(oilInKg.toBase(d("10"), MeasureUnit.L)).hasValueSatisfying(v -> assertThat(v).isEqualByComparingTo("9.2"));

        var eggsInPieces = new Conversion(BaseUnit.PIECE, null, d("0.06"));
        assertThat(eggsInPieces.toBase(d("1.2"), MeasureUnit.KG)).hasValueSatisfying(v -> assertThat(v).isEqualByComparingTo("20"));

        var onionsInKg = new Conversion(BaseUnit.KG, null, d("0.15"));
        assertThat(onionsInKg.toBase(d("10"), MeasureUnit.PIECE)).hasValueSatisfying(v -> assertThat(v).isEqualByComparingTo("1.5"));

        var yoghurtInL = new Conversion(BaseUnit.L, d("1.04"), null);
        assertThat(yoghurtInL.toBase(d("1.04"), MeasureUnit.KG)).hasValueSatisfying(v -> assertThat(v).isEqualByComparingTo("1"));
    }

    @Test
    void missingRuleGivesEmpty() {
        assertThat(new Conversion(BaseUnit.KG, null, null).toBase(d("1"), MeasureUnit.L)).isEmpty();
        assertThat(new Conversion(BaseUnit.PIECE, d("1"), null).toBase(d("1"), MeasureUnit.L)).isEmpty();
    }

    @Test
    void scaledResultHasSixDecimals() {
        assertThat(new Conversion(BaseUnit.KG, null, null).toBaseScaled(d("1"), MeasureUnit.G))
                .contains(new BigDecimal("0.001000"));
    }

    @Test
    void printedUnitsAreParsedButPackagingWordsAreNotUnits() {
        assertThat(MeasureUnit.parse("Stk")).contains(MeasureUnit.PIECE);
        assertThat(MeasureUnit.parse("Bd")).contains(MeasureUnit.PIECE);
        assertThat(MeasureUnit.parse("1L".replace("1", ""))).contains(MeasureUnit.L);
        assertThat(MeasureUnit.parse("kg")).contains(MeasureUnit.KG);
        assertThat(MeasureUnit.parse("Kiste")).isEmpty();
        assertThat(MeasureUnit.parse("Sack")).isEmpty();
        assertThat(MeasureUnit.parse("KRT")).isEmpty();
    }
}
