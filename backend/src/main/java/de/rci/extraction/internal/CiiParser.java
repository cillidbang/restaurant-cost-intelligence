package de.rci.extraction.internal;

import de.rci.extraction.ExtractedDocument;
import de.rci.extraction.ExtractedLine;
import de.rci.extraction.ExtractedTax;
import de.rci.extraction.LineHeuristics;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import javax.xml.XMLConstants;
import javax.xml.namespace.NamespaceContext;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Liest UN/CEFACT Cross Industry Invoice (ZUGFeRD 2.x, Factur-X, XRechnung-CII) ins Zwischenformat.
 * Der XML-Parser lädt keine DTDs und keine externen Entitäten (XXE).
 */
final class CiiParser {

    record Parsed(ExtractedDocument document, String profile, boolean headerOnly) {
    }

    private static final Map<String, String> NS = Map.of(
            "rsm", "urn:un:unece:uncefact:data:standard:CrossIndustryInvoice:100",
            "ram", "urn:un:unece:uncefact:data:standard:ReusableAggregateBusinessInformationEntity:100",
            "udt", "urn:un:unece:uncefact:data:standard:UnqualifiedDataType:100");

    private static final Map<String, String> UNIT_CODES = Map.ofEntries(Map.entry("C62", "Stk"),
            Map.entry("H87", "Stk"), Map.entry("XPP", "Stk"), Map.entry("KGM", "kg"), Map.entry("GRM", "g"),
            Map.entry("LTR", "l"), Map.entry("MLT", "ml"), Map.entry("XCR", "Kiste"), Map.entry("XCS", "Kiste"),
            Map.entry("XBX", "Karton"), Map.entry("XCT", "Karton"), Map.entry("XBG", "Sack"),
            Map.entry("XBO", "Flasche"), Map.entry("XPA", "Packung"), Map.entry("XBJ", "Eimer"),
            Map.entry("XBK", "Korb"), Map.entry("XTN", "Dose"), Map.entry("XCA", "Dose"));

    private final XPath xpath;

    CiiParser() {
        xpath = XPathFactory.newInstance().newXPath();
        xpath.setNamespaceContext(new NamespaceContext() {
            @Override
            public String getNamespaceURI(String prefix) {
                return NS.getOrDefault(prefix, XMLConstants.NULL_NS_URI);
            }

            @Override
            public String getPrefix(String uri) {
                return null;
            }

            @Override
            public Iterator<String> getPrefixes(String uri) {
                return null;
            }
        });
    }

    static boolean isCii(byte[] xml) {
        String head = new String(xml, 0, Math.min(xml.length, 2000), java.nio.charset.StandardCharsets.UTF_8);
        return head.contains("CrossIndustryInvoice");
    }

    Parsed parse(byte[] xml) throws Exception {
        Document doc = secureFactory().newDocumentBuilder().parse(new ByteArrayInputStream(xml));
        String profile = text(doc, "/rsm:CrossIndustryInvoice/rsm:ExchangedDocumentContext/ram:GuidelineSpecifiedDocumentContextParameter/ram:ID");
        String p = profile == null ? "" : profile.toLowerCase(Locale.ROOT);
        boolean headerOnly = p.contains("minimum") || p.contains("basicwl");

        String settlement = "/rsm:CrossIndustryInvoice/rsm:SupplyChainTradeTransaction/ram:ApplicableHeaderTradeSettlement";
        String agreement = "/rsm:CrossIndustryInvoice/rsm:SupplyChainTradeTransaction/ram:ApplicableHeaderTradeAgreement";
        String typeCode = text(doc, "/rsm:CrossIndustryInvoice/rsm:ExchangedDocument/ram:TypeCode");

        List<ExtractedTax> taxes = new ArrayList<>();
        for (Node t : nodes(doc, settlement + "/ram:ApplicableTradeTax")) {
            taxes.add(new ExtractedTax(number(text(t, "ram:RateApplicablePercent")), number(text(t, "ram:BasisAmount")),
                    number(text(t, "ram:CalculatedAmount"))));
        }

        List<ExtractedLine> lines = new ArrayList<>();
        if (!headerOnly) {
            for (Node item : nodes(doc, "/rsm:CrossIndustryInvoice/rsm:SupplyChainTradeTransaction/ram:IncludedSupplyChainTradeLineItem")) {
                lines.add(line(item, lines.size() + 1));
            }
            for (Node ac : nodes(doc, settlement + "/ram:SpecifiedTradeAllowanceCharge")) {
                lines.add(allowanceCharge(ac, lines.size() + 1));
            }
        }

        var document = new ExtractedDocument(
                "381".equals(typeCode) ? "CREDIT_NOTE" : "INVOICE",
                text(doc, agreement + "/ram:SellerTradeParty/ram:Name"),
                text(doc, agreement + "/ram:SellerTradeParty/ram:SpecifiedTaxRegistration/ram:ID[@schemeID='VA']"),
                text(doc, settlement + "/ram:SpecifiedTradeSettlementPaymentMeans/ram:PayeePartyCreditorFinancialAccount/ram:IBANID"),
                text(doc, "/rsm:CrossIndustryInvoice/rsm:ExchangedDocument/ram:ID"),
                date(text(doc, "/rsm:CrossIndustryInvoice/rsm:ExchangedDocument/ram:IssueDateTime/udt:DateTimeString")),
                date(text(doc, "/rsm:CrossIndustryInvoice/rsm:SupplyChainTradeTransaction/ram:ApplicableHeaderTradeDelivery/ram:ActualDeliverySupplyChainEvent/ram:OccurrenceDateTime/udt:DateTimeString")),
                date(text(doc, settlement + "/ram:SpecifiedTradePaymentTerms/ram:DueDateDateTime/udt:DateTimeString")),
                text(doc, settlement + "/ram:SpecifiedTradePaymentTerms/ram:Description"),
                Optional.ofNullable(text(doc, settlement + "/ram:InvoiceCurrencyCode")).orElse("EUR"),
                number(text(doc, settlement + "/ram:SpecifiedTradeSettlementHeaderMonetarySummation/ram:TaxBasisTotalAmount")),
                number(text(doc, settlement + "/ram:SpecifiedTradeSettlementHeaderMonetarySummation/ram:TaxTotalAmount")),
                number(text(doc, settlement + "/ram:SpecifiedTradeSettlementHeaderMonetarySummation/ram:GrandTotalAmount")),
                taxes,
                text(doc, settlement + "/ram:InvoiceReferencedDocument/ram:IssuerAssignedID"),
                lines, false, List.of());
        return new Parsed(document, profile, headerOnly);
    }

    private ExtractedLine line(Node item, int fallbackPosition) throws Exception {
        String name = text(item, "ram:SpecifiedTradeProduct/ram:Name");
        String quantity = number(text(item, "ram:SpecifiedLineTradeDelivery/ram:BilledQuantity"));
        String unitCode = attr(item, "ram:SpecifiedLineTradeDelivery/ram:BilledQuantity", "unitCode");
        String price = number(text(item, "ram:SpecifiedLineTradeAgreement/ram:NetPriceProductTradePrice/ram:ChargeAmount"));
        String basis = number(text(item, "ram:SpecifiedLineTradeAgreement/ram:NetPriceProductTradePrice/ram:BasisQuantity"));
        if (price != null && basis != null && new BigDecimal(basis).signum() > 0
                && new BigDecimal(basis).compareTo(BigDecimal.ONE) != 0) {
            price = new BigDecimal(price).divide(new BigDecimal(basis), MathContext.DECIMAL64).stripTrailingZeros()
                    .toPlainString();
        }
        String total = number(text(item, "ram:SpecifiedLineTradeSettlement/ram:SpecifiedTradeSettlementLineMonetarySummation/ram:LineTotalAmount"));
        String kind = LineHeuristics.kind(name, total == null ? null : new BigDecimal(total));
        String unit = unitCode == null ? null : UNIT_CODES.getOrDefault(unitCode, unitCode);
        LineHeuristics.Package pkg = "GOODS".equals(kind) && !isMeasure(unit)
                ? LineHeuristics.packageOf(name).orElse(null) : null;
        String lineId = text(item, "ram:AssociatedDocumentLineDocument/ram:LineID");
        int position = lineId != null && lineId.matches("\\d{1,6}") ? Integer.parseInt(lineId) : fallbackPosition;
        return new ExtractedLine(position, text(item, "ram:SpecifiedTradeProduct/ram:SellerAssignedID"), name,
                quantity, unit, pkg == null ? null : pkg.count(), pkg == null ? null : pkg.content(),
                pkg == null ? null : pkg.unit(), price, total, null, null,
                number(text(item, "ram:SpecifiedLineTradeSettlement/ram:ApplicableTradeTax/ram:RateApplicablePercent")),
                kind, null, null, List.of(), null, name);
    }

    private ExtractedLine allowanceCharge(Node ac, int position) throws Exception {
        boolean charge = "true".equalsIgnoreCase(text(ac, "ram:ChargeIndicator/udt:Indicator"));
        BigDecimal amount = new BigDecimal(Optional.ofNullable(number(text(ac, "ram:ActualAmount"))).orElse("0"));
        String total = (charge ? amount : amount.negate()).toPlainString();
        String reason = Optional.ofNullable(text(ac, "ram:Reason")).orElse(charge ? "Zuschlag" : "Rabatt");
        return new ExtractedLine(position, null, reason, "1", null, null, null, null, total, total, null, null,
                number(text(ac, "ram:CategoryTradeTax/ram:RateApplicablePercent")), charge ? "FEE" : "DISCOUNT", null,
                null, List.of(), null, reason);
    }

    private static boolean isMeasure(String unit) {
        return unit != null && List.of("kg", "g", "l", "ml").contains(unit);
    }

    private String text(Object context, String expr) throws Exception {
        String s = (String) xpath.evaluate(expr, context, XPathConstants.STRING);
        return s == null || s.isBlank() ? null : s.strip();
    }

    private String attr(Node context, String expr, String attribute) throws Exception {
        Node n = (Node) xpath.evaluate(expr, context, XPathConstants.NODE);
        if (n == null || n.getAttributes() == null || n.getAttributes().getNamedItem(attribute) == null) {
            return null;
        }
        return n.getAttributes().getNamedItem(attribute).getNodeValue();
    }

    private List<Node> nodes(Object context, String expr) throws Exception {
        NodeList list = (NodeList) xpath.evaluate(expr, context, XPathConstants.NODESET);
        List<Node> result = new ArrayList<>();
        for (int i = 0; i < list.getLength(); i++) {
            result.add(list.item(i));
        }
        return result;
    }

    /** CII-Dezimalzahl normalisiert, ohne überflüssige Nullen zu verlieren (2 Nachkommastellen bleiben). */
    private static String number(String s) {
        if (s == null) {
            return null;
        }
        return new BigDecimal(s.strip()).toPlainString();
    }

    /** Format 102 (JJJJMMTT) → ISO-Datum. */
    private static String date(String s) {
        if (s == null || !s.matches("\\d{8}")) {
            return s;
        }
        return s.substring(0, 4) + "-" + s.substring(4, 6) + "-" + s.substring(6, 8);
    }

    private static DocumentBuilderFactory secureFactory() throws Exception {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(true);
        f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        f.setFeature("http://xml.org/sax/features/external-general-entities", false);
        f.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        f.setXIncludeAware(false);
        f.setExpandEntityReferences(false);
        return f;
    }
}
