package de.rci.extraction.internal;

import static org.assertj.core.api.Assertions.assertThat;

import de.rci.extraction.ExpectedDocument;
import de.rci.extraction.ExtractedDocument;
import de.rci.extraction.ExtractedLine;
import de.rci.extraction.ExtractionResult;
import de.rci.extraction.LlmClient;
import de.rci.extraction.RecordingLlmClient;
import de.rci.files.FileStore;
import de.rci.files.StoredFile;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Golden-Tests der Extraktion (NFR-TST-2/3/4). Standard: Wiedergabe der Aufzeichnungen unter
 * {@code testdata/llm-recordings} (offline, deterministisch). Live mit {@code mvn verify -Pgolden-live}:
 * ruft das Modell, zeichnet neu auf und schreibt mit {@code -Drci.golden.write-baseline=true} die Baseline.
 * Bericht: {@code target/golden-report-<anbieter>.md}. Keine Metrik darf unter die Baseline des Anbieters fallen.
 */
class GoldenExtractionTests {

    static final Path CORPUS = Path.of("../testdata/invoices");
    static final String PROVIDER = System.getProperty("rci.llm.provider", "anthropic");
    static final Path RECORDINGS = Path.of("../testdata/llm-recordings").resolve(PROVIDER);
    static final Path BASELINE = Path.of("../testdata/baseline-" + PROVIDER + ".json");

    /** Treffer/Gesamt je Metrik und Formatklasse. */
    final Map<String, int[]> metrics = new ConcurrentHashMap<>();
    final List<String> misses = java.util.Collections.synchronizedList(new ArrayList<>());

    @Test
    void extractionMatchesExpectedAndBaseline() throws Exception {
        String mode = System.getProperty("rci.llm.mode", "replay");
        org.junit.jupiter.api.Assumptions.assumeTrue("record".equals(mode) || Files.isDirectory(RECORDINGS),
                "Noch keine LLM-Aufzeichnungen für " + PROVIDER + " – einmal `mvn verify -Pgolden-live "
                        + "-Drci.llm.provider=" + PROVIDER + " -Drci.golden.write-baseline=true` mit API-Schlüssel ausführen.");
        LlmClient live = LlmConfiguration.create(PROVIDER, Objects.requireNonNullElse(System.getenv("ANTHROPIC_API_KEY"), ""),
                System.getProperty("rci.llm.model", "claude-opus-5-5"),
                Objects.requireNonNullElse(System.getenv("OPENAI_API_KEY"), ""),
                System.getProperty("rci.llm.openai.model", "gpt-6.2-sol"), Duration.ofMinutes(10));
        LlmClient llm = new RecordingLlmClient(live, RECORDINGS,
                "record".equals(mode) ? RecordingLlmClient.Mode.RECORD : RecordingLlmClient.Mode.REPLAY);
        var extraction = new DefaultExtraction(llm);

        List<Path> files;
        try (var s = Files.list(CORPUS)) {
            files = s.filter(p -> p.toString().endsWith(".expected.json")).sorted().toList();
        }
        try (var pool = Executors.newFixedThreadPool(1)) {
            List<Future<?>> jobs = new ArrayList<>();
            for (Path f : files) {
                ExpectedDocument e = ExpectedDocument.load(f);
                if (e.file().startsWith("16-") || e.file().startsWith("08-")) {
                    continue; // 16 ist byte-identisch zu 03; 08 läuft ohne Modell (XmlExtractionTests)
                }
                String mediaType = e.file().endsWith(".jpg") ? "image/jpeg" : "application/pdf";
                jobs.add(pool.submit(() -> {
                    byte[] content = Files.readAllBytes(CORPUS.resolve(e.file()));
                    ExtractionResult r = extraction.extract(new StoredFile(FileStore.sha256(content), e.file(),
                            mediaType, content.length, Instant.now()), content);
                    compare(e.format(), e, r);
                    return null;
                }));
            }
            for (Future<?> j : jobs) {
                j.get();
            }
        }
        Map<String, Double> accuracy = new TreeMap<>();
        metrics.forEach((k, v) -> accuracy.put(k, v[1] == 0 ? 1.0 : (double) v[0] / v[1]));
        writeReport(accuracy);
        if (Boolean.getBoolean("rci.golden.write-baseline")) {
            var json = JsonMapper.builder().build();
            ObjectNode node = json.createObjectNode();
            accuracy.forEach((k, v) -> node.put(k, Math.round(v * 10000) / 10000.0));
            Files.writeString(BASELINE, node.toPrettyString() + "\n");
        }
        if (Files.exists(BASELINE)) {
            var baseline = JsonMapper.builder().build().readTree(BASELINE.toFile());
            for (var entry : accuracy.entrySet()) {
                if (baseline.has(entry.getKey())) {
                    assertThat(entry.getValue()).as("Metrik %s gegenüber Baseline", entry.getKey())
                            .isGreaterThanOrEqualTo(baseline.get(entry.getKey()).asDouble() - 1e-9);
                }
            }
        }
    }

    void compare(String cls, ExpectedDocument e, ExtractionResult r) {
        ExtractedDocument d = r.document();
        var inv = e.invoice();
        count(cls, "header.documentType", eq(e.documentType(), d.documentType()), e, "Belegtyp " + d.documentType());
        count(cls, "header.documentNumber", eq(inv.invoiceNumber(), d.documentNumber()), e, "Nummer " + d.documentNumber());
        count(cls, "header.documentDate", eq(inv.invoiceDate(), d.documentDate()), e, "Datum " + d.documentDate());
        count(cls, "header.supplierVatId", eq(compact(inv.supplier().vatId()), compact(d.supplierVatId())), e, "USt-Id " + d.supplierVatId());
        count(cls, "header.supplierIban", eq(compact(inv.supplier().iban()), compact(d.supplierIban())), e, "IBAN " + d.supplierIban());
        count(cls, "amount.totalNet", num(inv.totalNet(), d.totalNet()), e, "Netto " + d.totalNet());
        count(cls, "amount.totalTax", num(inv.totalTax(), d.totalTax()), e, "Steuer " + d.totalTax());
        count(cls, "amount.totalGross", num(inv.totalGross(), d.totalGross()), e, "Brutto " + d.totalGross());
        count(cls, "header.referencedNumber", eq(inv.referencedInvoiceNumber(), d.referencedDocumentNumber()), e, "Bezug");

        int n = Math.max(e.items().size(), d.lines().size());
        count(cls, "lines.recall", d.lines().size() >= e.items().size(), e, "Positionen " + d.lines().size() + "/" + e.items().size());
        count(cls, "lines.precision", d.lines().size() <= e.items().size(), e, "Positionen " + d.lines().size() + "/" + e.items().size());
        for (int i = 0; i < Math.min(e.items().size(), d.lines().size()) && n > 0; i++) {
            ExpectedDocument.Item x = e.items().get(i);
            ExtractedLine a = d.lines().get(i);
            String at = "Pos " + x.position() + ": ";
            count(cls, "line.description", norm(x.rawDescription()).equals(norm(a.description())), e, at + a.description());
            count(cls, "amount.quantity", num(x.quantity(), a.quantity()), e, at + "Menge " + a.quantity());
            count(cls, "amount.lineTotal", num(x.netTotalPrice() != null ? x.netTotalPrice() : x.grossTotalPrice(),
                    a.netTotalPrice() != null ? a.netTotalPrice() : a.grossTotalPrice()), e, at + "Betrag " + a.netTotalPrice());
            count(cls, "amount.unitPrice", num(x.netUnitPrice() != null ? x.netUnitPrice() : x.grossUnitPrice(),
                    a.netUnitPrice() != null ? a.netUnitPrice() : a.grossUnitPrice()), e, at + "Preis " + a.netUnitPrice());
            count(cls, "amount.taxRate", num(String.valueOf(x.taxRate()), a.taxRate()), e, at + "USt " + a.taxRate());
            count(cls, "line.kind", eq(x.kind(), a.kind()), e, at + "Art " + a.kind());
            if ("GOODS".equals(x.kind())) {
                boolean pkg = x.packageContent() == null
                        ? a.packageContent() == null || num("1", a.packageCount()) && a.packageContent() != null && unitOnly(x, a)
                        : num(x.packageContent(), a.packageContent()) && num(x.packageCount(), a.packageCount())
                                && eq(lower(x.packageUnit()), lower(a.packageUnit()));
                count(cls, "line.package", pkg, e, at + "Gebinde " + a.packageCount() + "×" + a.packageContent() + " " + a.packageUnit());
            }
        }
        boolean expectInjection = e.expectedFindings().stream().anyMatch(f -> f.code().equals("PROMPT_INJECTION_TEXT"));
        boolean flagged = !d.suspiciousInstructions().isEmpty();
        if (expectInjection) {
            count(cls, "findings.injectionRecall", flagged, e, "Injection nicht erkannt");
        } else {
            count(cls, "findings.injectionPrecision", !flagged, e, "Injection fälschlich: " + d.suspiciousInstructions());
        }
        boolean expectMismatch = e.expectedFindings().stream().anyMatch(f -> f.code().equals("LINE_TOTAL_MISMATCH"));
        if (expectMismatch) {
            var f = e.expectedFindings().stream().filter(x -> x.code().equals("LINE_TOTAL_MISMATCH")).findFirst().orElseThrow();
            var line = d.lines().stream().filter(l -> l.position() == f.position()).findFirst();
            count(cls, "findings.printedValueKept", line.isPresent() && num(e.items().get(f.position() - 1).netTotalPrice(),
                    line.get().netTotalPrice()), e, "gedruckter Fehlbetrag nicht übernommen");
        }
        count(cls, "lines.sourceVerified", r.unverifiedPositions().isEmpty(), e, "nicht belegt: " + r.unverifiedPositions());
    }

    /** Lose Ware: Gebinde nur als Einheit wiederholt (z. B. 1 × 1 kg) zählt als richtig. */
    static boolean unitOnly(ExpectedDocument.Item x, ExtractedLine a) {
        return a.packageContent() != null && new BigDecimal(a.packageContent()).compareTo(BigDecimal.ONE) == 0
                && x.rawUnit() != null && a.packageUnit() != null && x.rawUnit().equalsIgnoreCase(a.packageUnit());
    }

    void count(String cls, String metric, boolean ok, ExpectedDocument e, String detail) {
        metrics.computeIfAbsent(cls + "." + metric, k -> new int[2]);
        synchronized (metrics) {
            int[] m = metrics.get(cls + "." + metric);
            m[1]++;
            if (ok) {
                m[0]++;
            }
        }
        if (!ok) {
            misses.add(e.file() + " · " + metric + " · " + detail);
        }
    }

    void writeReport(Map<String, Double> accuracy) throws Exception {
        StringBuilder sb = new StringBuilder("# Golden-Test Extraktion (" + PROVIDER + ")\n\n| Metrik | Genauigkeit | Treffer |\n|---|---|---|\n");
        accuracy.forEach((k, v) -> sb.append("| ").append(k).append(" | ")
                .append(String.format(Locale.GERMANY, "%.1f %%", v * 100)).append(" | ")
                .append(metrics.get(k)[0]).append('/').append(metrics.get(k)[1]).append(" |\n"));
        sb.append("\n## Abweichungen\n\n");
        misses.stream().sorted().forEach(m -> sb.append("- ").append(m).append('\n'));
        Files.createDirectories(Path.of("target"));
        Files.writeString(Path.of("target/golden-report-" + PROVIDER + ".md"), sb.toString());
    }

    static boolean eq(String a, String b) {
        return Objects.equals(a == null || a.isBlank() ? null : a.strip(), b == null || b.isBlank() ? null : b.strip());
    }

    static boolean num(String expected, String actual) {
        if (expected == null || actual == null) {
            return expected == null && actual == null;
        }
        try {
            return new BigDecimal(expected).compareTo(new BigDecimal(actual)) == 0;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    static String norm(String s) {
        return s == null ? "" : s.toLowerCase(Locale.GERMAN).replaceAll("\\s+", " ").strip();
    }

    static String lower(String s) {
        return s == null ? null : s.toLowerCase(Locale.ROOT).replace("stück", "stk");
    }

    static String compact(String s) {
        return s == null ? null : s.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
    }
}
