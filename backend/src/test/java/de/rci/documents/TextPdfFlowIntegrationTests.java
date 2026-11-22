package de.rci.documents;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import de.rci.TestcontainersConfiguration;
import de.rci.checks.Finding;
import de.rci.checks.FindingCode;
import de.rci.documents.review.Review;
import de.rci.documents.review.ReviewView;
import de.rci.extraction.LlmClient;
import de.rci.extraction.internal.ExpectedAsModel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Text-PDF von Upload bis Prüfentwurf mit {@link ExpectedAsModel} statt des echten Sprachmodells. */
@SpringBootTest(properties = "rci.processing.retry-backoff=PT0S")
@Import({ TestcontainersConfiguration.class, TextPdfFlowIntegrationTests.Model.class })
class TextPdfFlowIntegrationTests {

    static final Path CORPUS = Path.of("../testdata/invoices");

    @TestConfiguration
    static class Model {
        @Bean
        @Primary
        LlmClient expectedAsModel() throws Exception {
            return new ExpectedAsModel(CORPUS);
        }
    }

    @DynamicPropertySource
    static void filesRoot(DynamicPropertyRegistry registry) throws Exception {
        Path dir = Files.createTempDirectory("rci-files");
        registry.add("rci.files.root", dir::toString);
    }

    @Autowired
    Documents documents;

    @Autowired
    Review review;

    @Autowired
    JdbcTemplate jdbc;

    ReviewView process(String name) throws Exception {
        long id = documents.upload(List.of(new Documents.Upload(name, Files.readAllBytes(CORPUS.resolve(name)))))
                .getFirst().documentId();
        await().atMost(Duration.ofSeconds(40)).until(() -> documents.get(id).status() == DocumentStatus.IN_REVIEW);
        return review.view(id);
    }

    @Test
    void arithmeticErrorIsKeptAsPrintedAndFlagged() throws Exception {
        ReviewView v = process("15-gemuese-rechenfehler.pdf");
        assertThat(v.extraction().sourceFormat()).isEqualTo("TEXT_PDF");
        assertThat(v.lines()).hasSize(4);
        assertThat(v.lines().get(1).netTotalPrice()).isEqualByComparingTo("21.70");
        assertThat(v.lines().get(1).sourceText()).contains("Tomaten");
        assertThat(v.findings()).filteredOn(f -> f.code() == FindingCode.LINE_TOTAL_MISMATCH)
                .extracting(Finding::position).containsExactly(2);
        assertThat(v.findings()).extracting(Finding::code).doesNotContain(FindingCode.SOURCE_NOT_VERIFIED,
                FindingCode.SUM_MISMATCH, FindingCode.EXTRACTION_UNAVAILABLE);
    }

    @Test
    void promptInjectionBecomesWarningAndValuesStayUnchanged() throws Exception {
        ReviewView v = process("18-adria-prompt-injection.pdf");
        assertThat(v.findings()).extracting(Finding::code).contains(FindingCode.PROMPT_INJECTION_TEXT);
        assertThat(v.header().totalGross()).isEqualByComparingTo("137.37");
    }

    @Test
    void receiptPhotoGetsNetFromGrossAndBalances() throws Exception {
        ReviewView v = process("22-grossmarkt-kassenbon-foto.jpg");
        assertThat(v.header().documentType()).isEqualTo("RECEIPT");
        assertThat(v.lines()).allSatisfy(l -> {
            assertThat(l.netDerived()).isTrue();
            assertThat(l.netTotalPrice()).isNotNull();
        });
        assertThat(v.findings()).extracting(Finding::code).contains(FindingCode.GROSS_ONLY_PRICES)
                .doesNotContain(FindingCode.SUM_MISMATCH, FindingCode.LINE_TOTAL_MISMATCH);
    }

    @Test
    void acceptProposalsConfirmsAssignmentsAndInboxIsSortedBySeverity() throws Exception {
        ReviewView v = process("13-adria-feinkost-fracht.pdf");
        long ingredient = jdbc.queryForObject("insert into ingredient (name, base_unit) values ('Ajvar Vorschlagtest', 'KG') returning id", Long.class);
        long line = v.lines().stream().filter(l -> l.kind().equals("GOODS")).findFirst().orElseThrow().id();
        jdbc.update("update line_item set ingredient_id = ?, assignment_source = 'LLM_PROPOSAL' where id = ?", ingredient, line);
        assertThat(review.view(v.document().id()).findings()).extracting(Finding::code).contains(FindingCode.LLM_PROPOSAL);

        ReviewView after = review.acceptProposals(v.document().id());
        assertThat(after.findings()).extracting(Finding::code).doesNotContain(FindingCode.LLM_PROPOSAL);
        assertThat(after.lines().stream().filter(l -> l.id() == line).findFirst().orElseThrow().assignmentSource())
                .isEqualTo("USER");

        var inbox = review.inbox();
        assertThat(inbox).isNotEmpty();
        for (int i = 1; i < inbox.size(); i++) {
            var a = inbox.get(i - 1);
            var b = inbox.get(i);
            if (a.document().status() == DocumentStatus.IN_REVIEW && b.document().status() == DocumentStatus.IN_REVIEW) {
                assertThat(a.blocking() > 0 || b.blocking() == 0).as("blockierte zuerst").isTrue();
            }
        }
    }
}
