package de.rci.documents;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import de.rci.TestcontainersConfiguration;
import de.rci.documents.review.ApproveInput;
import de.rci.documents.review.LineInput;
import de.rci.documents.review.NewIngredientInput;
import de.rci.documents.review.Review;
import de.rci.documents.review.ReviewView;
import de.rci.documents.review.SupplierChoiceInput;
import de.rci.ingredients.BaseUnit;
import de.rci.ingredients.IngredientInput;
import de.rci.prices.Prices;
import de.rci.shared.BusinessRuleException;
import de.rci.shared.Settings;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Schnitt 11: Revision nach Freigabe (ADR 0001), Auto-Freigabe (FR-DOC-9), Korrekturquote, Einstellungen. */
@SpringBootTest(properties = { "rci.processing.retry-backoff=PT0S", "rci.llm.api-key=" })
@Import(TestcontainersConfiguration.class)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class RevisionAndAutoApprovalIntegrationTests {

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
    Prices prices;

    @Autowired
    Settings settings;

    @Autowired
    JdbcTemplate jdbc;

    static long invoice;

    long upload(String name, byte[] content) {
        long id = documents.upload(List.of(new Documents.Upload(name, content))).getFirst().documentId();
        await().atMost(Duration.ofSeconds(40)).until(() -> documents.get(id).status() == DocumentStatus.IN_REVIEW
                || documents.get(id).status() == DocumentStatus.APPROVED);
        return id;
    }

    @Test
    @Order(1)
    void correctionAfterApprovalCreatesRevisionAndSupersedesPrices() throws Exception {
        invoice = upload("08.pdf", Files.readAllBytes(Path.of("../testdata/invoices/08-getraenke-zugferd-en16931.pdf")));
        ReviewView v = review.chooseSupplier(invoice, new SupplierChoiceInput(null, true));
        for (var l : v.lines()) {
            if (l.kind().equals("GOODS")) {
                v = review.createIngredient(invoice, new NewIngredientInput(l.id(),
                        new IngredientInput(l.description().split(" ")[0] + " Revision", BaseUnit.L, null, null)));
            }
        }
        review.approve(invoice, new ApproveInput(false));
        long helles = jdbc.queryForObject("select id from ingredient where name = 'Helles Revision'", Long.class);
        assertThat(prices.history(helles)).singleElement().satisfies(p -> assertThat(p.normalizedPrice()).isEqualByComparingTo("1.84"));

        v = review.reopen(invoice);
        assertThat(v.revisionNumber()).isEqualTo(2);
        assertThat(v.editable()).isTrue();
        assertThat(v.lines()).hasSize(7);
        assertThatThrownBy(() -> review.reprocess(invoice)).isInstanceOf(BusinessRuleException.class);

        var first = v.lines().getFirst();
        v = review.updateLine(invoice, first.id(), new LineInput(first.articleNumber(), first.description(), first.quantity(),
                first.unit(), first.packageCount(), first.packageContent(), first.packageUnit(), new BigDecimal("18.00"),
                new BigDecimal("216.00"), null, null, first.taxRate(), "GOODS", first.ingredientId(), null, null, null, null));
        // Summen stimmen mit dem korrigierten Betrag nicht mehr – Kopf mitkorrigieren
        var h = v.header();
        v = review.updateHeader(invoice, new de.rci.documents.review.HeaderInput(h.documentType(), h.supplierName(),
                h.supplierVatId(), h.supplierIban(), h.documentNumber(), h.documentDate(), h.deliveryDate(), h.dueDate(),
                h.paymentTerms(), new BigDecimal("338.00"), new BigDecimal("64.22"), new BigDecimal("402.22"),
                h.referencedDocumentNumber(), List.of(new ReviewView.Tax(new BigDecimal("19"), new BigDecimal("338.00"),
                        new BigDecimal("64.22")))));
        v = review.approve(invoice, new ApproveInput(true));

        assertThat(v.document().status()).isEqualTo(DocumentStatus.APPROVED);
        var history = prices.history(helles);
        assertThat(history).hasSize(2);
        assertThat(history).filteredOn(p -> p.superseded()).singleElement()
                .satisfies(p -> assertThat(p.normalizedPrice()).isEqualByComparingTo("1.84"));
        assertThat(history).filteredOn(p -> !p.superseded()).singleElement()
                .satisfies(p -> assertThat(p.normalizedPrice()).isEqualByComparingTo("1.80"));
        assertThat(prices.calculationPrice(helles, java.time.LocalDate.of(2026, 11, 20)).orElseThrow().price())
                .isEqualByComparingTo("1.80");
    }

    @Test
    @Order(2)
    void followUpInvoiceOfKnownSupplierIsAutoApprovedWhenEnabled() throws Exception {
        byte[] xml = Files.readAllBytes(Path.of("src/test/resources/xml/getraenke-folgerechnung.xml"));
        settings.update(Settings.AUTO_APPROVAL, "false");
        long manual = upload("folge-1.xml", xml);
        assertThat(documents.get(manual).status()).as("Schalter aus").isEqualTo(DocumentStatus.IN_REVIEW);
        review.reject(manual);

        settings.update(Settings.AUTO_APPROVAL, "true");
        byte[] second = new String(xml).replace("GO-2026-3611", "GO-2026-3612").getBytes();
        long auto = upload("folge-2.xml", second);
        assertThat(documents.get(auto).status()).isEqualTo(DocumentStatus.APPROVED);
        assertThat(documents.get(auto).autoApproved()).isTrue();
        settings.update(Settings.AUTO_APPROVAL, "false");
    }

    @Test
    @Order(3)
    void correctionRatesCountFieldEditsPerFormat() {
        var rates = review.correctionRates();
        assertThat(rates).anySatisfy(r -> {
            assertThat(r.sourceFormat()).isEqualTo("XML");
            assertThat(r.field()).isEqualTo("netUnitPrice");
            assertThat(r.corrections()).isGreaterThanOrEqualTo(1);
            assertThat(r.opportunities()).isGreaterThanOrEqualTo(7);
        });
    }

    @Test
    @Order(4)
    void settingsAreValidated() {
        assertThatThrownBy(() -> settings.update(Settings.PRICE_WINDOW_DAYS, "3")).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> settings.update("unbekannt", "1")).isInstanceOf(BusinessRuleException.class);
        assertThat(settings.update(Settings.TARGET_COST_RATIO, "0,28").get(Settings.TARGET_COST_RATIO)).isEqualTo("0.28");
        settings.update(Settings.TARGET_COST_RATIO, "0.30");
    }
}
