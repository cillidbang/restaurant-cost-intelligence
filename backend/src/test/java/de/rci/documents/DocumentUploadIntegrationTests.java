package de.rci.documents;

import static org.assertj.core.api.Assertions.assertThat;

import de.rci.TestcontainersConfiguration;
import de.rci.audit.AuditLog;
import de.rci.documents.UploadResult.Outcome;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class DocumentUploadIntegrationTests {

    static final Path CORPUS = Path.of("../testdata/invoices");

    @DynamicPropertySource
    static void filesRoot(DynamicPropertyRegistry registry) throws Exception {
        Path dir = Files.createTempDirectory("rci-files");
        registry.add("rci.files.root", dir::toString);
    }

    @Autowired
    Documents documents;

    @Autowired
    AuditLog auditLog;

    static Documents.Upload corpus(String name) throws Exception {
        return new Documents.Upload(name, Files.readAllBytes(CORPUS.resolve(name)));
    }

    @Test
    void byteIdenticalCopyIsRejectedAsDuplicate() throws Exception {
        var first = documents.upload(List.of(corpus("03-gemuese-text.pdf"))).getFirst();
        var copy = documents.upload(List.of(corpus("16-duplikat-datei.pdf"))).getFirst();

        assertThat(first.outcome()).isEqualTo(Outcome.CREATED);
        assertThat(copy.outcome()).isEqualTo(Outcome.DUPLICATE);
        assertThat(copy.documentId()).isEqualTo(first.documentId());
    }

    @Test
    void storesOriginalUnchangedAndListsIt() throws Exception {
        var upload = corpus("06-metzger-foto.jpg");
        long id = documents.upload(List.of(upload)).getFirst().documentId();

        assertThat(documents.content(id)).isEqualTo(upload.content());
        assertThat(documents.file(id).mediaType()).isEqualTo("image/jpeg");
        assertThat(documents.get(id).status()).isEqualTo(DocumentStatus.UPLOADED);
        assertThat(documents.find(new DocumentQuery(Set.of(DocumentStatus.UPLOADED), null, null, null)))
                .extracting(DocumentSummary::id).contains(id);
        assertThat(auditLog.find("PurchaseDocument", String.valueOf(id), "DOCUMENT_UPLOADED", 5)).hasSize(1);
    }

    @Test
    void unsupportedFileTypeIsRejected() {
        var result = documents.upload(List.of(new Documents.Upload("notiz.txt", "hallo".getBytes()))).getFirst();

        assertThat(result.outcome()).isEqualTo(Outcome.REJECTED);
        assertThat(result.message()).contains("nicht unterstützt");
    }

    @Test
    void everyCorpusFileIsAccepted() throws Exception {
        try (var files = Files.list(CORPUS)) {
            var uploads = files.filter(p -> !p.toString().endsWith(".json")).map(p -> {
                try {
                    return new Documents.Upload(p.getFileName().toString(), Files.readAllBytes(p));
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }).toList();
            assertThat(documents.upload(uploads)).extracting(UploadResult::outcome).doesNotContain(Outcome.REJECTED);
        }
    }
}
