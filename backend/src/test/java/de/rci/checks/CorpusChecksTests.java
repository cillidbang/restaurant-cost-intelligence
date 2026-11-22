package de.rci.checks;

import static org.assertj.core.api.Assertions.assertThat;

import de.rci.extraction.ExpectedDocument;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * NFR-TST-1: Die Rechenregeln liefern für jede Korpusdatei genau die erwarteten Rechenbefunde, wenn man das
 * Soll-Ergebnis (= gedruckte Werte) als Prüfentwurf nimmt.
 */
class CorpusChecksTests {

    static final Path CORPUS = Path.of("../testdata/invoices");
    static final Set<FindingCode> ARITHMETIC = Set.of(FindingCode.LINE_TOTAL_MISMATCH, FindingCode.SUM_MISMATCH,
            FindingCode.TAX_ROUNDING_DEVIATION, FindingCode.TAX_MISMATCH, FindingCode.GROSS_MISMATCH);

    static Stream<Path> corpus() throws IOException {
        return Files.list(CORPUS).filter(p -> p.toString().endsWith(".expected.json")).sorted();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("corpus")
    void arithmeticFindingsMatchExpected(Path file) {
        ExpectedDocument e = ExpectedDocument.load(file);
        var inv = e.invoice();
        boolean receipt = "RECEIPT".equals(e.documentType());
        var header = new DraftHeader(e.documentType(), 1L, inv.supplier().name(), inv.invoiceNumber(),
                LocalDate.parse(inv.invoiceDate()), dec(inv.totalNet()), dec(inv.totalTax()), dec(inv.totalGross()),
                inv.taxBreakdown().stream()
                        .map(t -> new DraftHeader.TaxLine(BigDecimal.valueOf(t.rate()), dec(t.net()), dec(t.tax()))).toList(),
                Set.of(), false, false);
        List<DraftLine> lines = e.items().stream().map(i -> new DraftLine(i.position(), i.position(), i.rawDescription(),
                dec(i.quantity()), dec(i.netUnitPrice()), dec(i.netTotalPrice()), dec(i.grossUnitPrice()),
                dec(i.grossTotalPrice()), BigDecimal.valueOf(i.taxRate()), i.kind(), 1L, "ALIAS", null, false, false,
                null, null, true, true, null, 1L)).toList();

        var actual = Checks.check(header, lines, CheckContext.empty()).stream()
                .filter(f -> ARITHMETIC.contains(f.code()))
                .map(f -> f.code() + "@" + f.position()).toList();
        var expected = e.expectedFindings().stream()
                .filter(f -> ARITHMETIC.stream().anyMatch(c -> c.name().equals(f.code())))
                .map(f -> f.code() + "@" + (FindingCode.valueOf(f.code()) == FindingCode.LINE_TOTAL_MISMATCH ? f.position() : null))
                .toList();
        assertThat(actual).as(receipt ? "Kassenbon (brutto)" : "Rechnung").containsExactlyInAnyOrderElementsOf(expected);
    }

    static BigDecimal dec(String v) {
        return v == null ? null : new BigDecimal(v);
    }
}
