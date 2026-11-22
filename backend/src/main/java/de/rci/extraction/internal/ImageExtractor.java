package de.rci.extraction.internal;

import de.rci.extraction.ExtractedDocument;
import de.rci.extraction.ExtractedLine;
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
import java.util.Locale;
import java.util.Set;
import org.springframework.core.io.ClassPathResource;

/**
 * Bild-Pfad (FR-EXT-1): Scan, Foto oder Seitenbild an das Vision-Modell; je Position liefert es die gedruckte Zeile
 * wörtlich. Diese wird unscharf gegen die Vergleichszeilen (OCR bzw. Textschicht) abgeglichen: Treffer liefern
 * Quellzeile und Lage, ohne Treffer gilt die Position als nicht gegengeprüft (FR-EXT-3).
 */
final class ImageExtractor {

    static final String PROMPT_VERSION = "extraction-image-v1";
    static final double MIN_SIMILARITY = 0.5;
    private static final String PROMPT = load();

    private final LlmClient llm;

    ImageExtractor(LlmClient llm) {
        this.llm = llm;
    }

    ExtractionResult extract(String sha256, byte[] content, String mediaType, SourceFormat format,
            List<SourceLine> reference) {
        LlmClient.Part image = "application/pdf".equals(mediaType) ? new LlmClient.Pdf(content)
                : new LlmClient.Image(content, mediaType);
        var request = new LlmClient.Request(sha256 + "-" + PROMPT_VERSION, PROMPT_VERSION, PROMPT,
                List.of(image, new LlmClient.Text("Übertrage diesen Beleg in das Schema.")), 32000);
        LlmClient.Response<LlmDocument> response = llm.complete(request, LlmDocument.class);
        ExtractedDocument raw = TextPdfExtractor.map(response.value(), new TextLayer.Result(List.of(), List.of()));
        Set<Integer> unverified = new LinkedHashSet<>();
        List<ExtractedLine> lines = new ArrayList<>();
        for (ExtractedLine l : raw.lines()) {
            String printed = l.sourceText() != null ? l.sourceText() : l.description();
            SourceLine best = bestMatch(printed, reference);
            if (best == null) {
                unverified.add(l.position());
                lines.add(l);
            } else {
                lines.add(new ExtractedLine(l.position(), l.articleNumber(), l.description(), l.quantity(), l.unit(),
                        l.packageCount(), l.packageContent(), l.packageUnit(), l.netUnitPrice(), l.netTotalPrice(),
                        l.grossUnitPrice(), l.grossTotalPrice(), l.taxRate(), l.kind(), l.discountTargetPosition(),
                        l.creditKind(), List.of(best.id()), best.page(), printed));
            }
        }
        Set<String> suspicious = new LinkedHashSet<>(raw.suspiciousInstructions());
        reference.stream().map(SourceLine::text).filter(TextPdfExtractor::looksLikeInstruction).forEach(suspicious::add);
        ExtractedDocument doc = new ExtractedDocument(raw.documentType(), raw.supplierName(), raw.supplierVatId(),
                raw.supplierIban(), raw.documentNumber(), raw.documentDate(), raw.deliveryDate(), raw.dueDate(),
                raw.paymentTerms(), raw.currency(), raw.totalNet(), raw.totalTax(), raw.totalGross(), raw.taxBreakdown(),
                raw.referencedDocumentNumber(), lines, raw.multipleDocumentsDetected(), List.copyOf(suspicious));
        List<String> notices = grossOnly(doc) ? List.of("GROSS_ONLY_PRICES") : List.of();
        return new ExtractionResult(format, doc, response.model(), PROMPT_VERSION, response.rawJson(), notices,
                reference, unverified);
    }

    /** Kassenbon bzw. nur Bruttopreise gedruckt (FR-DOC-12). */
    static boolean grossOnly(ExtractedDocument d) {
        return "RECEIPT".equals(d.documentType()) || (!d.lines().isEmpty()
                && d.lines().stream().allMatch(l -> l.netTotalPrice() == null && l.grossTotalPrice() != null));
    }

    /** Vergleichszeile mit der größten Übereinstimmung der Wörter (Anteil der Wörter der gedruckten Zeile). */
    static SourceLine bestMatch(String printed, List<SourceLine> reference) {
        Set<String> wanted = tokens(printed);
        if (wanted.isEmpty()) {
            return null;
        }
        SourceLine best = null;
        double score = 0;
        for (SourceLine r : reference) {
            Set<String> have = tokens(r.text());
            long common = wanted.stream().filter(w -> have.stream().anyMatch(h -> similar(w, h))).count();
            double s = (double) common / wanted.size();
            if (s > score) {
                score = s;
                best = r;
            }
        }
        return score >= MIN_SIMILARITY ? best : null;
    }

    /** Gleiches Wort, auch mit einem OCR-Fehler (zwei bei langen Wörtern). */
    static boolean similar(String a, String b) {
        if (a.equals(b)) {
            return true;
        }
        int max = Math.max(a.length(), b.length()) >= 8 ? 2 : 1;
        return a.length() >= 4 && Math.abs(a.length() - b.length()) <= max && distance(a, b, max) <= max;
    }

    private static int distance(String a, String b, int limit) {
        int[] prev = new int[b.length() + 1];
        int[] cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            prev[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            int rowMin = cur[0];
            for (int j = 1; j <= b.length(); j++) {
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
                rowMin = Math.min(rowMin, cur[j]);
            }
            if (rowMin > limit) {
                return rowMin;
            }
            int[] t = prev;
            prev = cur;
            cur = t;
        }
        return prev[b.length()];
    }

    static Set<String> tokens(String s) {
        Set<String> t = new LinkedHashSet<>();
        if (s == null) {
            return t;
        }
        for (String w : s.toLowerCase(Locale.GERMAN).replace(',', '.').split("[^\\p{L}\\p{N}.]+")) {
            String x = w.replaceAll("^\\.+|\\.+$", "");
            if (x.length() >= 2) {
                t.add(x);
            }
        }
        return t;
    }

    /** Summen je Steuersatz passen zu den Positionen (Text-Pfad → bei Abweichung zusätzlich als Bild lesen). */
    static boolean sumsMatch(ExtractedDocument d) {
        if (d.taxBreakdown().isEmpty() || d.lines().isEmpty()) {
            return true;
        }
        boolean gross = grossOnly(d);
        for (var t : d.taxBreakdown()) {
            BigDecimal rate = new BigDecimal(t.rate());
            BigDecimal sum = d.lines().stream().filter(l -> l.taxRate() != null && new BigDecimal(l.taxRate()).compareTo(rate) == 0)
                    .map(l -> gross ? l.grossTotalPrice() : l.netTotalPrice()).filter(v -> v != null)
                    .map(BigDecimal::new).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal printed = gross ? new BigDecimal(t.net()).add(new BigDecimal(t.tax())) : new BigDecimal(t.net());
            if (sum.subtract(printed).abs().compareTo(new BigDecimal("0.01")) > 0) {
                return false;
            }
        }
        return true;
    }

    private static String load() {
        try {
            return new String(new ClassPathResource("prompts/" + PROMPT_VERSION + ".txt").getInputStream().readAllBytes(),
                    StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
