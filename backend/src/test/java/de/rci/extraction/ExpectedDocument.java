package de.rci.extraction;

import java.nio.file.Path;
import java.util.List;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/** Soll-Ergebnis einer Korpusdatei ({@code testdata/invoices/*.expected.json}), nur die geprüften Felder. */
public record ExpectedDocument(String file, String format, String documentType, Invoice invoice, List<Item> items,
        List<Finding> expectedFindings) {

    public record Invoice(String invoiceNumber, String invoiceDate, String deliveryDate, String dueDate,
            String referencedInvoiceNumber, Supplier supplier, String totalNet, String totalTax, String totalGross,
            List<Tax> taxBreakdown) {
    }

    public record Supplier(String name, String vatId, String iban) {
    }

    public record Tax(int rate, String net, String tax) {
    }

    public record Item(int position, String articleNumber, String rawDescription, String quantity, String rawUnit,
            String packageCount, String packageContent, String packageUnit, String netUnitPrice,
            String netTotalPrice, String grossUnitPrice, String grossTotalPrice, int taxRate, String kind,
            String expectedIngredient, Boolean ingredientAmbiguous, int sourcePage) {
    }

    public record Finding(String code, Integer position, String detail) {
    }

    public String invoiceNumber() {
        return invoice.invoiceNumber();
    }

    public String invoiceDate() {
        return invoice.invoiceDate();
    }

    public String vatId() {
        return invoice.supplier().vatId();
    }

    public String iban() {
        return invoice.supplier().iban();
    }

    public String totalGross() {
        return invoice.totalGross();
    }

    public static ExpectedDocument load(Path path) {
        return JsonMapper.builder().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build()
                .readValue(path.toFile(), ExpectedDocument.class);
    }
}
