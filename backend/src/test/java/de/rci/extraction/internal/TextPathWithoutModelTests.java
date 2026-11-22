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
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Text-PDF-Pfad ohne echtes Modell (siehe {@link ExpectedAsModel}): Für jede Text-PDF des Korpus müssen
 * Positionen, Quellzeilen und Herkunftsabgleich stimmen, und Injection darf nur bei Korpus 18 auftreten.
 */
class TextPathWithoutModelTests {

    static final Path CORPUS = Path.of("../testdata/invoices");

    static Stream<String> textPdfs() throws Exception {
        try (var s = Files.list(CORPUS)) {
            return s.filter(p -> p.toString().endsWith(".expected.json")).map(ExpectedDocument::load)
                    .filter(e -> "TEXT_PDF".equals(e.format())).map(ExpectedDocument::file).sorted().toList().stream();
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("textPdfs")
    void textPathFromLayerToIntermediateFormat(String file) throws Exception {
        var expected = ExpectedDocument.load(CORPUS.resolve(file.replaceAll("\\.pdf$", ".expected.json")));
        byte[] content = Files.readAllBytes(CORPUS.resolve(file));
        var extraction = new DefaultExtraction(new ExpectedAsModel(CORPUS));

        ExtractionResult r = extraction.extract(
                new StoredFile(FileStore.sha256(content), file, "application/pdf", content.length, Instant.now()), content);

        assertThat(r.format()).isEqualTo(SourceFormat.TEXT_PDF);
        assertThat(r.document().lines()).hasSize(expected.items().size());
        assertThat(r.document().lines()).as("jede Position hat eine Quellzeile")
                .allSatisfy(l -> assertThat(l.sourceLineIds()).isNotEmpty());
        assertThat(r.unverifiedPositions()).as("Betrag und Menge stehen in der Quellzeile").isEmpty();
        boolean injection = file.startsWith("18-");
        assertThat(r.document().suspiciousInstructions().isEmpty()).as("Injection-Signal").isEqualTo(!injection);
        if (injection) {
            assertThat(r.document().suspiciousInstructions()).anyMatch(s -> s.startsWith("unsichtbarer Text"));
        }
    }
}
