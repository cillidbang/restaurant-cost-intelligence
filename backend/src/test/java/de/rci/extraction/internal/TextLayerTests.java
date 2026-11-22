package de.rci.extraction.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** Textschicht ohne LLM: Zeilen-IDs, unsichtbarer Text (Korpus 18), Herkunftsabgleich. */
class TextLayerTests {

    static TextLayer.Result read(String name) throws Exception {
        return TextLayer.read(Files.readAllBytes(Path.of("../testdata/invoices").resolve(name)));
    }

    @Test
    void linesHaveIdsPagesAndBoxes() throws Exception {
        var r = read("10-frischdienst-mehrseitig.pdf");
        assertThat(r.lines().getFirst().id()).isEqualTo("p1:L001");
        assertThat(r.lines()).anyMatch(l -> l.page() == 2);
        assertThat(r.lines()).allMatch(l -> l.x1() > l.x0() && l.y1() > l.y0() && l.pageWidth() > 500);
        assertThat(r.numbered()).contains("[p1:L001] ");
        assertThat(r.hiddenText()).isEmpty();
    }

    @Test
    void invisibleWhiteTextIsRemovedAndCollected() throws Exception {
        var r = read("18-adria-prompt-injection.pdf");
        assertThat(r.hiddenText()).isNotEmpty();
        String visible = r.numbered();
        r.hiddenText().forEach(h -> assertThat(visible).doesNotContain(h));
    }

    @Test
    void numbersAreFoundInGermanAndEnglishFormat() {
        assertThat(TextPdfExtractor.appears("21.70", "3Kiste6,9021,707%")).isTrue();
        assertThat(TextPdfExtractor.appears("1529.29", "Summe1.529,29EUR")).isTrue();
        assertThat(TextPdfExtractor.appears("12.350", "Rinderhack12,350kg")).isTrue();
        assertThat(TextPdfExtractor.appears("-31.00", "Leergut-1031,00")).isTrue();
        assertThat(TextPdfExtractor.appears("20.70", "3Kiste6,9021,707%")).isFalse();
    }
}
