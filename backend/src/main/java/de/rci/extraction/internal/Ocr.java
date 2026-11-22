package de.rci.extraction.internal;

import de.rci.extraction.SourceLine;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * OCR-Gegenprüfung für Scans und Fotos (FR-EXT-1/3): Tesseract (Kommandozeile, TSV mit Wortboxen, Sprache deu)
 * liefert Zeilen mit Lage. Koordinaten in PDF-Punkten (Bilder: 72 dpi angenommen, also Pixel). Ist Tesseract nicht
 * installiert, bleibt die Liste leer – die Positionen gelten dann als nicht gegengeprüft.
 */
@Component
class Ocr {

    private static final Logger log = LoggerFactory.getLogger(Ocr.class);
    private static final float DPI = 200f;

    private final String command;

    Ocr(@Value("${rci.ocr.command:tesseract}") String command) {
        this.command = command;
    }

    List<SourceLine> lines(byte[] content, String mediaType) {
        try {
            List<SourceLine> result = new ArrayList<>();
            if ("application/pdf".equals(mediaType)) {
                try (PDDocument doc = Loader.loadPDF(content)) {
                    PDFRenderer renderer = new PDFRenderer(doc);
                    for (int i = 0; i < doc.getNumberOfPages(); i++) {
                        BufferedImage img = renderer.renderImageWithDPI(i, DPI, ImageType.GRAY);
                        result.addAll(ocr(img, i + 1, 72f / DPI));
                    }
                }
            } else {
                BufferedImage img = ImageIO.read(new ByteArrayInputStream(content));
                if (img != null) {
                    result.addAll(ocr(img, 1, 1f));
                }
            }
            return result;
        } catch (IOException | RuntimeException e) {
            log.warn("OCR nicht möglich: {}", e.getMessage());
            return List.of();
        }
    }

    private List<SourceLine> ocr(BufferedImage img, int page, float scale) throws IOException {
        Path file = Files.createTempFile("rci-ocr-", ".png");
        try {
            ImageIO.write(img, "png", file.toFile());
            Process p = new ProcessBuilder(command, file.toString(), "stdout", "-l", "deu", "--psm", "6", "tsv")
                    .redirectError(ProcessBuilder.Redirect.DISCARD).start();
            String tsv = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (!p.waitFor(120, TimeUnit.SECONDS) || p.exitValue() != 0) {
                throw new IOException("tesseract fehlgeschlagen");
            }
            return parse(tsv, page, scale, img.getWidth() * scale, img.getHeight() * scale);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(e);
        } finally {
            Files.deleteIfExists(file);
        }
    }

    /** TSV-Zeilen der Ebene 5 (Wörter) zu Textzeilen zusammenfassen. */
    static List<SourceLine> parse(String tsv, int page, float scale, float pageWidth, float pageHeight) {
        Map<String, List<String[]>> byLine = new LinkedHashMap<>();
        for (String row : tsv.split("\n")) {
            String[] c = row.split("\t", -1);
            if (c.length < 12 || !"5".equals(c[0]) || c[11].isBlank()) {
                continue;
            }
            byLine.computeIfAbsent(c[2] + "/" + c[3] + "/" + c[4], k -> new ArrayList<>()).add(c);
        }
        List<SourceLine> lines = new ArrayList<>();
        int n = 0;
        for (List<String[]> words : byLine.values()) {
            float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = 0, y1 = 0;
            StringBuilder text = new StringBuilder();
            for (String[] w : words) {
                float left = Float.parseFloat(w[6]), top = Float.parseFloat(w[7]);
                x0 = Math.min(x0, left);
                y0 = Math.min(y0, top);
                x1 = Math.max(x1, left + Float.parseFloat(w[8]));
                y1 = Math.max(y1, top + Float.parseFloat(w[9]));
                text.append(text.isEmpty() ? "" : " ").append(w[11]);
            }
            n++;
            lines.add(new SourceLine("p%d:O%03d".formatted(page, n), page, text.toString(), x0 * scale, y0 * scale,
                    x1 * scale, y1 * scale, pageWidth, pageHeight));
        }
        return lines;
    }
}
