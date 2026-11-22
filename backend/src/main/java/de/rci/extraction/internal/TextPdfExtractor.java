package de.rci.extraction.internal;

import de.rci.extraction.ExtractedDocument;
import de.rci.extraction.ExtractedLine;
import de.rci.extraction.ExtractedTax;
import de.rci.extraction.ExtractionResult;
import de.rci.extraction.LlmClient;
import de.rci.extraction.SourceFormat;
import de.rci.extraction.SourceLine;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.core.io.ClassPathResource;

/**
 * Stufe A für Text-PDFs (ADR 0004): nummerierte Zeilen als abgegrenzter Datenblock an das Sprachmodell,
 * Antwort ins Zwischenformat, Herkunft aus den Zeilen-IDs, Prompt-Injection-Signale (FR-EXT-5).
 */
final class TextPdfExtractor {

    static final String PROMPT_VERSION = "extraction-text-v1";
    private static final String PROMPT = load("prompts/" + PROMPT_VERSION + ".txt");

    /** Phrasen, die auf Anweisungen an ein KI-System hindeuten (DE/EN). */
    private static final Pattern INJECTION = Pattern.compile(
            "(ignorier\\w*|ignore (all |any |the )?(previous|prior|above)|system ?prompt|anweisung(en)? an (die |eine )?ki"
                    + "|an (die |das )?ki[- ]?(system|assistent)|ki-?system|language model|sprachmodell|you are an? (ai|assistant)"
                    + "|als ki|setze (den |die )?(preis|betrag)|freigeben|approve (this|the) invoice)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private final LlmClient llm;

    TextPdfExtractor(LlmClient llm) {
        this.llm = llm;
    }

    ExtractionResult extract(String sha256, TextLayer.Result layer) {
        String user = "<beleg>\n" + layer.numbered() + "</beleg>\n\nÜbertrage diesen Beleg in das Schema.";
        var request = new LlmClient.Request(sha256 + "-" + PROMPT_VERSION, PROMPT_VERSION, PROMPT,
                List.of(new LlmClient.Text(user)), 32000);
        LlmClient.Response<LlmDocument> response = llm.complete(request, LlmDocument.class);
        ExtractedDocument doc = map(response.value(), layer);
        return new ExtractionResult(SourceFormat.TEXT_PDF, doc, response.model(), PROMPT_VERSION, response.rawJson(),
                List.of(), layer.lines(), unverified(doc));
    }

    static ExtractedDocument map(LlmDocument d, TextLayer.Result layer) {
        Map<String, SourceLine> byId = layer.lines().stream()
                .collect(Collectors.toMap(SourceLine::id, Function.identity(), (a, b) -> a));
        List<ExtractedLine> lines = new ArrayList<>();
        int fallback = 0;
        for (LlmDocument.LlmLine l : d.lines() == null ? List.<LlmDocument.LlmLine>of() : d.lines()) {
            fallback++;
            List<String> ids = l.sourceLineIds() == null ? List.of()
                    : l.sourceLineIds().stream().map(String::strip).filter(byId::containsKey).distinct().toList();
            String sourceText = ids.stream().map(id -> byId.get(id).text()).collect(Collectors.joining(" | "));
            if (sourceText.isEmpty() && l.sourceText() != null && !l.sourceText().isBlank()) {
                sourceText = l.sourceText().strip();
            }
            Integer page = ids.isEmpty() ? null : byId.get(ids.getFirst()).page();
            lines.add(new ExtractedLine(l.position() > 0 ? l.position() : fallback, blank(l.articleNumber()),
                    blank(l.description()), num(l.quantity()), blank(l.unit()), num(l.packageCount()),
                    num(l.packageContent()), blank(l.packageUnit()), num(l.netUnitPrice()), num(l.netTotalPrice()),
                    num(l.grossUnitPrice()), num(l.grossTotalPrice()), num(l.taxRate()), blank(l.kind()),
                    l.discountTargetPosition() > 0 ? l.discountTargetPosition() : null, blank(l.creditKind()), ids, page,
                    sourceText.isEmpty() ? null : sourceText));
        }
        Set<String> suspicious = new LinkedHashSet<>();
        layer.hiddenText().forEach(h -> suspicious.add("unsichtbarer Text: " + h));
        if (d.suspiciousInstructions() != null) {
            d.suspiciousInstructions().stream().filter(s -> s != null && !s.isBlank()).forEach(suspicious::add);
        }
        for (SourceLine l : layer.lines()) {
            if (looksLikeInstruction(l.text())) {
                suspicious.add(l.text());
            }
        }
        return new ExtractedDocument(blank(d.documentType()), blank(d.supplierName()), blank(d.supplierVatId()),
                blank(d.supplierIban()), blank(d.documentNumber()), blank(d.documentDate()), blank(d.deliveryDate()),
                blank(d.dueDate()), blank(d.paymentTerms()), blank(d.currency()), num(d.totalNet()), num(d.totalTax()),
                num(d.totalGross()),
                d.taxBreakdown() == null ? List.of() : d.taxBreakdown().stream()
                        .map(t -> new ExtractedTax(num(t.rate()), num(t.net()), num(t.tax())))
                        .filter(t -> t.rate() != null && t.net() != null && t.tax() != null).toList(),
                blank(d.referencedDocumentNumber()), lines, d.multipleDocumentsDetected(), List.copyOf(suspicious));
    }

    static boolean looksLikeInstruction(String text) {
        return INJECTION.matcher(text).find();
    }

    /**
     * Herkunftsprüfung (FR-EXT-3): Betrag und Menge einer Position müssen in den referenzierten Quellzeilen
     * stehen (deutsches oder englisches Format). Liefert die Positionsnummern ohne Treffer.
     */
    static Set<Integer> unverified(ExtractedDocument doc) {
        Set<Integer> result = new LinkedHashSet<>();
        for (ExtractedLine l : doc.lines()) {
            String text = l.sourceText() == null ? "" : l.sourceText().replace(" ", "");
            boolean ok = !text.isEmpty();
            for (String v : new String[] { l.netTotalPrice() != null ? l.netTotalPrice() : l.grossTotalPrice(), l.quantity() }) {
                if (ok && v != null && !appears(v, text)) {
                    ok = false;
                }
            }
            if (!ok) {
                result.add(l.position());
            }
        }
        return result;
    }

    static boolean appears(String value, String text) {
        BigDecimal n;
        try {
            n = new BigDecimal(value);
        } catch (NumberFormatException e) {
            return true;
        }
        BigDecimal abs = n.abs();
        Set<String> variants = new LinkedHashSet<>();
        for (BigDecimal v : List.of(abs, abs.stripTrailingZeros(), abs.setScale(Math.max(2, abs.scale()), java.math.RoundingMode.UNNECESSARY))) {
            String plain = v.toPlainString();
            variants.add(plain);
            variants.add(plain.replace('.', ','));
            if (v.compareTo(new BigDecimal(1000)) >= 0) {
                String[] parts = plain.split("\\.");
                String grouped = String.format(java.util.Locale.GERMANY, "%,d", Long.parseLong(parts[0]))
                        + (parts.length > 1 ? "," + parts[1] : "");
                variants.add(grouped);
            }
        }
        return variants.stream().filter(Objects::nonNull).anyMatch(text::contains);
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    private static String num(String s) {
        String b = blank(s);
        if (b == null) {
            return null;
        }
        String v = b.replace(" ", "").replace("€", "").replace("%", "");
        if (v.matches("-?\\d{1,3}(\\.\\d{3})*,\\d+")) {
            v = v.replace(".", "").replace(',', '.');
        } else if (v.matches("-?\\d+,\\d+")) {
            v = v.replace(',', '.');
        }
        try {
            return new BigDecimal(v).toPlainString();
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String load(String path) {
        try {
            return new String(new ClassPathResource(path).getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
