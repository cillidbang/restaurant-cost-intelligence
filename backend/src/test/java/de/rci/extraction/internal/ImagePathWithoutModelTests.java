package de.rci.extraction.internal;

import static org.assertj.core.api.Assertions.assertThat;

import de.rci.extraction.ExpectedDocument;
import de.rci.extraction.ExtractionResult;
import de.rci.extraction.SourceFormat;
import de.rci.files.FileStore;
import de.rci.files.StoredFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

/**
 * Bild-Pfad und Mischformat ohne echtes Modell ({@link ExpectedAsModel}), aber mit echter OCR (Tesseract):
 * Positionen werden über die gedruckte Zeile mit der OCR abgeglichen und erhalten Quellzeile und Lage.
 */
class ImagePathWithoutModelTests {

    static final Path CORPUS = Path.of("../testdata/invoices");

    @BeforeAll
    static void tesseractInstalled() {
        try {
            Assumptions.assumeTrue(new ProcessBuilder("tesseract", "--version").start().waitFor() == 0,
                    "Tesseract nicht installiert");
        } catch (Exception e) {
            Assumptions.abort("Tesseract nicht installiert");
        }
    }

    ExtractionResult extract(String file, String mediaType) throws Exception {
        byte[] content = Files.readAllBytes(CORPUS.resolve(file));
        return new DefaultExtraction(new ExpectedAsModel(CORPUS)).extract(
                new StoredFile(FileStore.sha256(content), file, mediaType, content.length, Instant.now()), content);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({ "04-gemuese-scan.pdf,application/pdf,SCAN", "06-metzger-foto.jpg,image/jpeg,PHOTO",
            "22-grossmarkt-kassenbon-foto.jpg,image/jpeg,PHOTO", "23-frischdienst-scan-zweiseitig.pdf,application/pdf,SCAN" })
    void imagePositionsAreCrossCheckedWithOcr(String file, String mediaType, SourceFormat format) throws Exception {
        var expected = ExpectedDocument.load(CORPUS.resolve(file.replaceAll("\\.[a-z]+$", ".expected.json")));
        ExtractionResult r = extract(file, mediaType);

        assertThat(r.format()).isEqualTo(format);
        assertThat(r.document().lines()).hasSize(expected.items().size());
        assertThat(r.sourceLines()).as("OCR-Zeilen").isNotEmpty();
        long verified = r.document().lines().stream().filter(l -> !r.unverifiedPositions().contains(l.position())).count();
        assertThat((double) verified / expected.items().size()).as("Anteil gegengeprüfter Positionen").isGreaterThanOrEqualTo(0.8);
        assertThat(r.document().lines()).filteredOn(l -> !r.unverifiedPositions().contains(l.position()))
                .allSatisfy(l -> assertThat(l.sourceLineIds()).hasSize(1));
        if (file.startsWith("23-")) {
            assertThat(r.sourceLines()).as("OCR liest beide Seiten").anyMatch(l -> l.page() == 2);
        }
    }

    @Test
    void receiptHasGrossOnlyNotice() throws Exception {
        ExtractionResult r = extract("22-grossmarkt-kassenbon-foto.jpg", "image/jpeg");
        assertThat(r.document().documentType()).isEqualTo("RECEIPT");
        assertThat(r.notices()).contains("GROSS_ONLY_PRICES");
    }

    @Test
    void minimumXmlTakesHeaderFromXmlAndLinesFromVisibleDocument() throws Exception {
        var expected = ExpectedDocument.load(CORPUS.resolve("19-baeckerei-zugferd-minimum.expected.json"));
        ExtractionResult r = extract("19-baeckerei-zugferd-minimum.pdf", "application/pdf");
        assertThat(r.format()).isEqualTo(SourceFormat.XML_HEADER_ONLY);
        assertThat(r.notices()).contains("HEADER_ONLY_XML");
        assertThat(r.document().totalGross()).isEqualTo("358.24");
        assertThat(r.document().lines()).hasSize(expected.items().size());
        assertThat(r.unverifiedPositions()).isEmpty();
    }
}
