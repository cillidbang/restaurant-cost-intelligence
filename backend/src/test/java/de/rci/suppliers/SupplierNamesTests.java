package de.rci.suppliers;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SupplierNamesTests {

    @Test
    void removesLegalFormsAndPunctuation() {
        assertThat(SupplierNames.normalize("Gastro Großmarkt Süd GmbH & Co. KG")).isEqualTo("gastro großmarkt süd");
        assertThat(SupplierNames.normalize("Gemüse Huber e.K.")).isEqualTo("gemüse huber");
        assertThat(SupplierNames.normalize("Bäckerei Sonnleitner OHG")).isEqualTo("bäckerei sonnleitner");
    }

    @Test
    void similarNamesMatchDifferentOnesDoNot() {
        String a = SupplierNames.normalize("Metzgerei Brandl GmbH");
        assertThat(SupplierNames.similarity(a, SupplierNames.normalize("Metzgerei Brandl"))).isEqualTo(1.0);
        assertThat(SupplierNames.similarity(a, SupplierNames.normalize("Metzgerei Brand1 GmbH"))).isGreaterThanOrEqualTo(0.9);
        assertThat(SupplierNames.similarity(a, SupplierNames.normalize("Metzgerei Huber GmbH"))).isLessThan(0.9);
    }

    @Test
    void compactsIdentifiers() {
        assertThat(SupplierNames.compact("de77 7015 0000 0055 1200 88")).isEqualTo("DE77701500000055120088");
        assertThat(SupplierNames.compact("  ")).isNull();
    }
}
