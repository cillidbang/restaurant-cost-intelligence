package de.rci.documents;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import de.rci.TestcontainersConfiguration;
import de.rci.checks.Finding;
import de.rci.checks.FindingCode;
import de.rci.documents.review.ApproveInput;
import de.rci.documents.review.HeaderInput;
import de.rci.documents.review.LineInput;
import de.rci.documents.review.NewIngredientInput;
import de.rci.documents.review.Review;
import de.rci.documents.review.ReviewView;
import de.rci.documents.review.SupplierChoiceInput;
import de.rci.ingredients.Aliases;
import de.rci.ingredients.BaseUnit;
import de.rci.ingredients.IngredientInput;
import de.rci.shared.BusinessRuleException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Schnitt 4: ZUGFeRD-XML bis zur Freigabe ohne LLM (Abnahme aus Issue #22). */
@SpringBootTest(properties = { "rci.processing.retry-backoff=PT0S", "jobrunr.background-job-server.poll-interval-in-seconds=5",
        "rci.llm.api-key=" })
@Import(TestcontainersConfiguration.class)
class ReviewFlowIntegrationTests {

    static final Path CORPUS = Path.of("../testdata/invoices");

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
    Aliases aliases;

    @Autowired
    JdbcTemplate jdbc;

    long upload(String name) throws Exception {
        var result = documents.upload(List.of(new Documents.Upload(name, Files.readAllBytes(CORPUS.resolve(name)))))
                .getFirst();
        long id = result.documentId();
        await().atMost(Duration.ofSeconds(40)).until(() -> documents.get(id).status() == DocumentStatus.IN_REVIEW
                || documents.get(id).status() == DocumentStatus.APPROVED);
        return id;
    }

    static List<FindingCode> open(ReviewView v) {
        return v.findings().stream().filter(Finding::open).map(Finding::code).distinct().toList();
    }

    @Test
    void zugferdInvoiceFromUploadToApproval() throws Exception {
        long id = upload("08-getraenke-zugferd-en16931.pdf");
        ReviewView v = review.view(id);

        assertThat(v.extraction().sourceFormat()).isEqualTo("XML");
        assertThat(v.lines()).hasSize(7);
        assertThat(v.findings()).extracting(Finding::code).contains(FindingCode.NEW_SUPPLIER, FindingCode.HEADER_MISSING);
        assertThat(v.canApprove()).isFalse();

        v = review.chooseSupplier(id, new SupplierChoiceInput(null, true));
        assertThat(v.supplier().name()).isEqualTo("Getränke Oberland GmbH");
        assertThat(open(v)).containsOnly(FindingCode.NO_INGREDIENT);

        for (var line : v.lines()) {
            if (line.kind().equals("GOODS")) {
                String name = line.description().split(" ")[0];
                v = review.createIngredient(id, new NewIngredientInput(line.id(),
                        new IngredientInput(name, BaseUnit.L, null, null)));
            }
        }
        assertThat(open(v)).isEmpty();
        var helles = v.lines().getFirst();
        assertThat(helles.baseQuantity()).isEqualByComparingTo("120");
        assertThat(helles.normalizedPrice()).isEqualByComparingTo("1.84");

        v = review.approve(id, new ApproveInput(false));
        assertThat(v.document().status()).isEqualTo(DocumentStatus.APPROVED);
        assertThat(v.editable()).isFalse();
        assertThat(jdbc.queryForObject("select count(*) from purchase_price where document_id = ?", Long.class, id))
                .isEqualTo(3L);
        assertThat(aliases.find(v.supplier().id(), "B100", "egal")).isPresent()
                .get().extracting(a -> a.packageDefinition().content()).isEqualTo(new BigDecimal("0.500000"));

        assertThatThrownBy(() -> review.approve(id, new ApproveInput(true))).isInstanceOf(BusinessRuleException.class);
        assertThat(jdbc.queryForObject("select count(*) from purchase_price where document_id = ?", Long.class, id))
                .isEqualTo(3L);
    }

    @Test
    void textPdfGetsEmptyDraftForManualEntryAndLineChecksApply() throws Exception {
        long id = upload("15-gemuese-rechenfehler.pdf");
        ReviewView v = review.view(id);
        assertThat(v.lines()).isEmpty();
        assertThat(v.findings()).extracting(Finding::code).contains(FindingCode.EXTRACTION_UNAVAILABLE);

        v = review.updateHeader(id, new HeaderInput("INVOICE", "Gemüse Huber e.K.", "DE298765432", null, "4802/26",
                LocalDate.of(2026, 10, 26), null, null, null, new BigDecimal("45.00"), new BigDecimal("3.15"),
                new BigDecimal("48.15"), null, List.of(new ReviewView.Tax(new BigDecimal("7"), new BigDecimal("45.00"),
                        new BigDecimal("3.15")))));
        v = review.addLine(id, new LineInput("T31", "Tomaten Roma 6kg Kiste", new BigDecimal("3"), "Kiste", null, null,
                null, new BigDecimal("6.90"), new BigDecimal("21.70"), null, null, new BigDecimal("7"), "GOODS", null,
                null, null, null, null));
        long line = v.lines().getFirst().id();
        assertThat(v.findings()).extracting(Finding::code)
                .contains(FindingCode.LINE_TOTAL_MISMATCH, FindingCode.SUM_MISMATCH, FindingCode.NO_INGREDIENT);

        v = review.acknowledge(id, new de.rci.documents.review.AckInput(FindingCode.LINE_TOTAL_MISMATCH, line));
        assertThat(v.findings()).filteredOn(f -> f.code() == FindingCode.LINE_TOTAL_MISMATCH)
                .allMatch(Finding::acknowledged);

        v = review.createIngredient(id, new NewIngredientInput(line, new IngredientInput("Tomate", BaseUnit.KG, null, null)));
        assertThat(open(v)).contains(FindingCode.PACKAGE_CONTENT_MISSING);
    }

    static BigDecimal d(String v) {
        return new BigDecimal(v);
    }

    static LineInput goods(String article, String text, String qty, String unit, String content, String pkgUnit,
            String price, String total, String rate) {
        return new LineInput(article, text, d(qty), unit, content == null ? null : BigDecimal.ONE,
                content == null ? null : d(content), pkgUnit, d(price), d(total), null, null, d(rate), "GOODS", null,
                null, null, null, null);
    }

    @Test
    void creditNoteReturnIsLinkedToOriginAndReducesQuantityAtOriginPrice() throws Exception {
        long invoice = upload("01-grossmarkt-text-gemischt.pdf");
        review.updateHeader(invoice, new HeaderInput("INVOICE", "Gastro Großmarkt Süd GmbH & Co. KG", "DE811234561", null,
                "RE 2026-104512", LocalDate.of(2026, 10, 2), null, null, null, d("52.20"), d("3.65"), d("55.85"), null,
                List.of(new ReviewView.Tax(d("7"), d("52.20"), d("3.65")))));
        ReviewView v = review.chooseSupplier(invoice, new SupplierChoiceInput(null, true));
        v = review.addLine(invoice, goods("100877", "TOMATEN ROMA 6KG KI", "3", "KI", "6", "kg", "17.40", "52.20", "7"));
        v = review.createIngredient(invoice, new NewIngredientInput(v.lines().getFirst().id(),
                new IngredientInput("Tomate Gutschrifttest", BaseUnit.KG, null, null)));
        assertThat(v.lines().getFirst().normalizedPrice()).isEqualByComparingTo("2.9");
        review.approve(invoice, new ApproveInput(false));

        long credit = upload("11-grossmarkt-gutschrift.pdf");
        v = review.updateHeader(credit, new HeaderInput("CREDIT_NOTE", "Gastro Großmarkt Süd GmbH & Co. KG", "DE811234561",
                null, "GS-2026-002231", LocalDate.of(2026, 10, 7), null, null, null, d("17.40"), d("1.22"), d("18.62"),
                "RE 2026-104512", List.of(new ReviewView.Tax(d("7"), d("17.40"), d("1.22")))));
        v = review.chooseSupplier(credit, new SupplierChoiceInput(v.supplier() == null ? null : v.supplier().id(), false));
        v = review.addLine(credit, goods("100877", "TOMATEN ROMA 6KG KI - RETOURE VERDORBEN", "1", "KI", null, null,
                "17.40", "17.40", "7"));

        var line = v.lines().getFirst();
        assertThat(v.originDocumentId()).isEqualTo(invoice);
        assertThat(line.originLineItemId()).isNotNull();
        assertThat(line.ingredientName()).isEqualTo("Tomate Gutschrifttest");
        assertThat(line.creditKind()).isEqualTo("RETURN");
        assertThat(open(v)).isEmpty();

        review.approve(credit, new ApproveInput(false));
        var record = jdbc.queryForMap("select base_quantity, effective_amount, price_date from purchase_price where document_id = ?", credit);
        assertThat((BigDecimal) record.get("base_quantity")).isEqualByComparingTo("-6");
        assertThat((BigDecimal) record.get("effective_amount")).isEqualByComparingTo("-17.40");
        assertThat(record.get("price_date").toString()).isEqualTo("2026-10-02");
    }

    @Test
    void creditNoteWithoutApprovedOriginIsBlocked() throws Exception {
        long credit = upload("21-frischdienst-vergleichbarkeit.pdf");
        ReviewView v = review.updateHeader(credit, new HeaderInput("CREDIT_NOTE", "Unbekannt GmbH", null, null, "GS-1",
                LocalDate.of(2026, 10, 7), null, null, null, null, null, null, "RE-GIBTS-NICHT", List.of()));
        assertThat(v.findings()).extracting(Finding::code).contains(FindingCode.ORIGIN_MISSING);
    }
}
