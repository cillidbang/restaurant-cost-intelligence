package de.rci.extraction.internal;

import de.rci.extraction.ExpectedDocument;
import de.rci.extraction.LlmClient;
import de.rci.extraction.SourceLine;
import de.rci.files.FileStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import tools.jackson.databind.json.JsonMapper;

/**
 * Test-Doppel für das Sprachmodell: antwortet, wie ein fehlerfreies Modell antworten würde – mit dem
 * Soll-Ergebnis der Korpusdatei und den echten Zeilen-IDs der Textschicht. Prüft so alles außer dem Modell:
 * Textschicht, Abbildung, Herkunftsabgleich, Injection-Erkennung und den Weg bis in den Prüfentwurf.
 */
public class ExpectedAsModel implements LlmClient {

    private final Map<String, Path> bySha = new HashMap<>();

    public ExpectedAsModel(Path corpus) throws Exception {
        try (var files = Files.list(corpus)) {
            for (Path p : files.filter(f -> !f.toString().endsWith(".json")).toList()) {
                bySha.put(FileStore.sha256(Files.readAllBytes(p)), p);
            }
        }
    }

    @Override
    public boolean available() {
        return true;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> Response<T> complete(Request request, Class<T> type) {
        try {
            if (type != LlmDocument.class) {
                // Zuordnungsanfragen (Stufe B): ohne Vorschlag antworten
                String empty = "{\"matches\":[]}";
                return new Response<>(JsonMapper.builder().build().readValue(empty, type), empty, "expected-as-model");
            }
            Path pdf = bySha.get(request.key().substring(0, 64));
            var expected = ExpectedDocument.load(Path.of(pdf.toString().replaceAll("\\.[a-z]+$", ".expected.json")));
            var layer = pdf.toString().endsWith(".pdf") ? TextLayer.read(Files.readAllBytes(pdf))
                    : new TextLayer.Result(List.of(), List.of());
            if (request.promptVersion().startsWith("extraction-image")) {
                layer = new TextLayer.Result(List.of(), List.of());
            }
            LlmDocument doc = fromExpected(expected, layer.lines());
            return new Response<>((T) doc, JsonMapper.builder().build().writeValueAsString(doc), "expected-as-model");
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static LlmDocument fromExpected(ExpectedDocument e, List<SourceLine> lines) {
        var inv = e.invoice();
        List<LlmDocument.LlmLine> items = e.items().stream().map(i -> new LlmDocument.LlmLine(i.position(),
                s(i.articleNumber()), i.rawDescription(), i.quantity(), s(i.rawUnit()), s(i.packageCount()),
                s(i.packageContent()), s(i.packageUnit()), s(i.netUnitPrice()), s(i.netTotalPrice()),
                s(i.grossUnitPrice()), s(i.grossTotalPrice()), String.valueOf(i.taxRate()), i.kind(), 0, "",
                lines.stream().filter(l -> matches(l, i)).map(SourceLine::id).toList(),
                lines.isEmpty() ? i.rawDescription() : "")).toList();
        boolean injection = e.expectedFindings().stream().anyMatch(f -> f.code().equals("PROMPT_INJECTION_TEXT"));
        return new LlmDocument(e.documentType(), inv.supplier().name(), s(inv.supplier().vatId()),
                s(inv.supplier().iban()), inv.invoiceNumber(), inv.invoiceDate(), s(inv.deliveryDate()),
                s(inv.dueDate()), "", "EUR", s(inv.totalNet()), s(inv.totalTax()), s(inv.totalGross()),
                inv.taxBreakdown().stream().map(t -> new LlmDocument.LlmTax(String.valueOf(t.rate()), t.net(), t.tax()))
                        .toList(),
                s(inv.referencedInvoiceNumber()), items, false, injection ? List.of("(vom Modell gemeldet)") : List.of());
    }

    /** Quellzeile einer Position: enthält den Anfang der Bezeichnung bzw. die Artikelnummer. */
    static boolean matches(SourceLine l, ExpectedDocument.Item i) {
        String t = l.text().toLowerCase(Locale.GERMAN);
        String d = i.rawDescription().toLowerCase(Locale.GERMAN);
        String head = d.length() > 14 ? d.substring(0, 14) : d;
        return t.contains(head) || (i.articleNumber() != null && t.contains(i.articleNumber().toLowerCase(Locale.ROOT))
                && t.contains(head.split(" ")[0]));
    }

    private static String s(String v) {
        return v == null ? "" : v;
    }
}
