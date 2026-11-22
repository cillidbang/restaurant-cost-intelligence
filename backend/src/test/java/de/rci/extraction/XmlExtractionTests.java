package de.rci.extraction;

import static org.assertj.core.api.Assertions.assertThat;

import de.rci.files.StoredFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** XML-Pfad gegen das Soll-Ergebnis des Korpus (Golden-Test ohne LLM). */
class XmlExtractionTests {

    static final Path CORPUS = Path.of("../testdata/invoices");

    final Extraction extraction = newExtraction();

    static Extraction newExtraction() {
        try {
            var c = Class.forName("de.rci.extraction.internal.DefaultExtraction").getDeclaredConstructor(LlmClient.class);
            c.setAccessible(true);
            return (Extraction) c.newInstance(new LlmClient() {
                public boolean available() {
                    return false;
                }

                public <T> Response<T> complete(Request request, Class<T> type) {
                    throw new UnsupportedOperationException();
                }
            });
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    ExtractionResult extract(String name, String mediaType) throws Exception {
        byte[] content = Files.readAllBytes(CORPUS.resolve(name));
        return extraction.extract(new StoredFile("x", name, mediaType, content.length, Instant.now()), content);
    }

    @Test
    void en16931LinesMatchExpected() throws Exception {
        ExtractionResult r = extract("08-getraenke-zugferd-en16931.pdf", "application/pdf");
        ExpectedDocument expected = ExpectedDocument.load(CORPUS.resolve("08-getraenke-zugferd-en16931.expected.json"));

        assertThat(r.format()).isEqualTo(SourceFormat.XML);
        ExtractedDocument d = r.document();
        assertThat(d.documentNumber()).isEqualTo(expected.invoiceNumber());
        assertThat(d.documentDate()).isEqualTo(expected.invoiceDate());
        assertThat(d.supplierVatId()).isEqualTo(expected.vatId());
        assertThat(d.supplierIban()).isEqualTo(expected.iban());
        assertThat(d.totalGross()).isEqualTo(expected.totalGross());
        assertThat(d.lines()).hasSize(expected.items().size());
        for (int i = 0; i < d.lines().size(); i++) {
            ExtractedLine line = d.lines().get(i);
            ExpectedDocument.Item item = expected.items().get(i);
            assertThat(line.description()).as("Pos %d", i + 1).isEqualTo(item.rawDescription());
            assertThat(new java.math.BigDecimal(line.quantity())).isEqualByComparingTo(item.quantity());
            assertThat(line.netTotalPrice()).isEqualTo(item.netTotalPrice());
            assertThat(line.kind()).as("Art Pos %d", i + 1).isEqualTo(item.kind());
            if (item.packageContent() != null) {
                assertThat(line.packageCount()).isEqualTo(item.packageCount());
                assertThat(new java.math.BigDecimal(line.packageContent())).isEqualByComparingTo(item.packageContent());
                assertThat(line.packageUnit()).isEqualTo(item.packageUnit());
            }
        }
    }

    @Test
    void minimumProfileGivesHeaderOnly() throws Exception {
        ExtractionResult r = extract("19-baeckerei-zugferd-minimum.pdf", "application/pdf");
        assertThat(r.format()).isEqualTo(SourceFormat.XML_HEADER_ONLY);
        assertThat(r.notices()).contains("HEADER_ONLY_XML");
        assertThat(r.document().lines()).isEmpty();
        assertThat(r.document().totalGross()).isEqualTo("358.24");
    }

    @Test
    void pdfWithoutXmlIsClassifiedButNotYetExtracted() throws Exception {
        assertThat(extract("03-gemuese-text.pdf", "application/pdf").format()).isEqualTo(SourceFormat.TEXT_PDF);
        assertThat(extract("04-gemuese-scan.pdf", "application/pdf").format()).isEqualTo(SourceFormat.SCAN);
        assertThat(extract("06-metzger-foto.jpg", "image/jpeg").format()).isEqualTo(SourceFormat.PHOTO);
        assertThat(extract("03-gemuese-text.pdf", "application/pdf").notices()).contains("EXTRACTION_UNAVAILABLE");
    }

    @Test
    void xxeIsRejected() {
        byte[] evil = """
                <?xml version="1.0"?><!DOCTYPE x [<!ENTITY e SYSTEM "file:///etc/passwd">]>
                <rsm:CrossIndustryInvoice xmlns:rsm="urn:un:unece:uncefact:data:standard:CrossIndustryInvoice:100">&e;</rsm:CrossIndustryInvoice>
                """.getBytes();
        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> extraction.extract(new StoredFile("x", "a.xml", "application/xml", evil.length, Instant.now()), evil))
                .isInstanceOf(ExtractionFailedException.class);
    }
}
