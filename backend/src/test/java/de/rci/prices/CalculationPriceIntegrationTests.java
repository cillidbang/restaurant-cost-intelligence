package de.rci.prices;

import static org.assertj.core.api.Assertions.assertThat;

import de.rci.TestcontainersConfiguration;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** Kalkulationspreis (FR-PRC-4): gewichteter 90-Tage-Durchschnitt, veraltet, Preisnachlass, je Supplier. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class CalculationPriceIntegrationTests {

    @Autowired
    Prices prices;

    @Autowired
    JdbcTemplate jdbc;

    long ingredient;
    long supplierA;
    long supplierB;
    long document;
    long revision;

    @BeforeEach
    void setUp() {
        ingredient = id("insert into ingredient (name, base_unit) values ('Zwiebel " + System.nanoTime() + "', 'KG') returning id");
        supplierA = id("insert into supplier (name, normalized_name) values ('A', 'a') returning id");
        supplierB = id("insert into supplier (name, normalized_name) values ('B', 'b') returning id");
        jdbc.update("insert into stored_file values ('f" + System.nanoTime() + "', 'x.pdf', 'application/pdf', 1, now())");
        String sha = jdbc.queryForObject("select sha256 from stored_file order by uploaded_at desc limit 1", String.class);
        document = id("insert into purchase_document (file_sha256, status, uploaded_at) values ('" + sha + "', 'APPROVED', now()) returning id");
        revision = id("insert into document_revision (document_id, number, state) values (" + document + ", 1, 'APPROVED') returning id");
    }

    long id(String sql) {
        return jdbc.queryForObject(sql, Long.class);
    }

    void price(long supplier, String date, String qty, String amount) {
        jdbc.update("""
                insert into purchase_price (ingredient_id, supplier_id, line_item_id, revision_id, document_id, price_date,
                  base_quantity, effective_amount, normalized_price)
                values (?, ?, 0, ?, ?, ?::date, ?::numeric, ?::numeric, case when ?::numeric = 0 then null else ?::numeric / ?::numeric end)""",
                ingredient, supplier, revision, document, date, qty, amount, qty, amount, qty);
    }

    @Test
    void weightedAverageOverWindowAndAllSuppliers() {
        price(supplierA, "2026-10-01", "25", "25.00"); // 1,00 €/kg
        price(supplierB, "2026-10-20", "75", "90.00"); // 1,20 €/kg
        price(supplierA, "2026-05-01", "10", "5.00");  // außerhalb des Fensters

        var c = prices.calculationPrice(ingredient, LocalDate.of(2026, 11, 1)).orElseThrow();
        assertThat(c.price()).isEqualByComparingTo("1.15");
        assertThat(c.stale()).isFalse();
        assertThat(prices.bySupplier(ingredient, LocalDate.of(2026, 11, 1)))
                .extracting(SupplierPrice::supplierId).containsExactly(supplierA, supplierB);
    }

    @Test
    void lastKnownPriceIsUsedAndMarkedStaleWhenNothingInWindow() {
        price(supplierA, "2026-03-01", "10", "12.00");
        var c = prices.calculationPrice(ingredient, LocalDate.of(2026, 11, 1)).orElseThrow();
        assertThat(c.price()).isEqualByComparingTo("1.2");
        assertThat(c.stale()).isTrue();
    }

    @Test
    void priceReductionLowersAverageAndReturnLowersQuantity() {
        price(supplierA, "2026-10-01", "10", "20.00");
        price(supplierA, "2026-10-01", "0", "-2.00");   // Preisnachlass
        assertThat(prices.calculationPrice(ingredient, LocalDate.of(2026, 10, 2)).orElseThrow().price())
                .isEqualByComparingTo("1.8");
        price(supplierA, "2026-10-01", "-5", "-10.00"); // Retoure zum Ursprungspreis
        assertThat(prices.calculationPrice(ingredient, LocalDate.of(2026, 10, 2)).orElseThrow().price())
                .isEqualByComparingTo("1.6");
    }

    @Test
    void changeAgainstPreviousWindow() {
        price(supplierA, "2026-07-01", "10", "10.00");
        price(supplierA, "2026-10-15", "10", "11.20");
        var c = prices.calculationPrice(ingredient, LocalDate.of(2026, 11, 1)).orElseThrow();
        assertThat(c.changePercent()).isEqualByComparingTo("12.0");
    }

    @Test
    void noPriceWithoutRecords() {
        assertThat(prices.calculationPrice(ingredient, LocalDate.of(2026, 11, 1))).isEmpty();
    }
}
