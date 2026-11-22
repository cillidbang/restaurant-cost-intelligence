package de.rci.checks;

import static de.rci.checks.FindingCode.*;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Alle Prüfregeln aus Spezifikation § 6.4 als reine Funktion (ADR 0005): kein Zustand, keine Datenbank,
 * kein LLM. Toleranzen sind Startwerte und am Korpus zu kalibrieren.
 */
public final class Checks {

    static final BigDecimal CENT = new BigDecimal("0.01");
    static final BigDecimal HALF_CENT = new BigDecimal("0.005");
    private static final MathContext MC = MathContext.DECIMAL64;

    private Checks() {
    }

    public static List<Finding> check(DraftHeader header, List<DraftLine> lines, CheckContext ctx) {
        var out = new ArrayList<Finding>();
        new Run(header, lines, ctx, out).all();
        out.sort(Comparator.comparing(Finding::severity).thenComparing(f -> f.position() == null ? 0 : f.position()));
        return out;
    }

    private record Run(DraftHeader h, List<DraftLine> lines, CheckContext ctx, List<Finding> out) {

        void all() {
            header();
            if (h.multipleDocumentsDetected()) {
                add(MULTIPLE_DOCUMENTS, null, "Die Datei scheint mehrere Belege zu enthalten. Bitte einzeln hochladen.");
            }
            if (h.suspiciousInstructions()) {
                add(PROMPT_INJECTION_TEXT, null,
                        "Der Beleg enthält Anweisungen an KI-Systeme. Die Werte wurden nachgeprüft; bitte trotzdem genau ansehen.");
            }
            for (String notice : h.notices()) {
                switch (notice) {
                    case "HEADER_ONLY_XML" -> add(HEADER_ONLY_XML, null,
                            "Die eingebettete XML enthält nur Kopf und Summen; Positionen stammen aus dem sichtbaren Beleg.");
                    case "EXTRACTION_UNAVAILABLE" -> add(EXTRACTION_UNAVAILABLE, null,
                            "Keine automatische Extraktion: Kein Sprachmodell konfiguriert (API-Schlüssel fehlt) oder Format nicht "
                                    + "lesbar. Bitte Kopf und Positionen von Hand erfassen oder nach dem Eintragen des "
                                    + "Schlüssels „Erneut verarbeiten“.");
                    case "GROSS_ONLY_PRICES" -> add(GROSS_ONLY_PRICES, null,
                            "Nur Bruttopreise gedruckt; Nettowerte sind aus dem Steuersatz berechnet.");
                    default -> {
                    }
                }
            }
            for (DraftLine l : lines) {
                line(l);
            }
            sums();
        }

        void header() {
            var missing = new ArrayList<String>();
            if (h.supplierId() == null) {
                missing.add("Supplier");
            }
            if (blank(h.documentNumber())) {
                missing.add("Belegnummer");
            }
            if (h.documentDate() == null) {
                missing.add("Belegdatum");
            }
            if (!missing.isEmpty()) {
                add(HEADER_MISSING, null, String.join(", ", missing) + " fehlt.");
            }
            if (ctx.newSupplier()) {
                add(NEW_SUPPLIER, null, "Supplier „" + Objects.requireNonNullElse(h.supplierName(), "?")
                        + "“ ist noch nicht bekannt. Bitte anlegen oder einem vorhandenen zuordnen.");
            }
            if (ctx.ibanChanged()) {
                add(IBAN_CHANGED, null, "Die gedruckte IBAN ist für diesen Supplier neu. Bitte prüfen (Betrugsrisiko).");
            }
            if (ctx.duplicateOfDocument() != null) {
                add(DUPLICATE_INVOICE_NUMBER, null, "Belegnummer " + h.documentNumber()
                        + " gibt es bei diesem Supplier bereits (Beleg " + ctx.duplicateOfDocument() + ").");
            }
            if (ctx.originMissing()) {
                add(ORIGIN_MISSING, null,
                        "Die referenzierte Ursprungsrechnung ist noch nicht freigegeben oder nicht vorhanden.");
            }
        }

        void line(DraftLine l) {
            BigDecimal unit = l.netUnitPrice() != null ? l.netUnitPrice() : l.grossUnitPrice();
            BigDecimal total = l.netTotalPrice() != null ? l.netTotalPrice() : l.grossTotalPrice();
            if (l.quantity() != null && unit != null && total != null && !"DISCOUNT".equals(l.kind())) {
                BigDecimal calc = l.quantity().multiply(unit, MC);
                BigDecimal tol = l.quantity().abs().multiply(HALF_CENT, MC).add(CENT);
                if (calc.subtract(total).abs().compareTo(tol) > 0) {
                    add(LINE_TOTAL_MISMATCH, l, fmt(l.quantity(), 0) + " × " + fmt(unit, 2) + " = "
                            + fmt(calc.setScale(2, RoundingMode.HALF_UP), 2) + ", gedruckt " + fmt(total, 2) + ".");
                }
            }
            if (total == null) {
                add(SUM_MISMATCH, l, "Positionsbetrag fehlt.");
            }
            if (l.goods()) {
                if (l.ingredientId() == null) {
                    add(NO_INGREDIENT, l, l.newIngredientName() != null
                            ? "Neue Zutat „" + l.newIngredientName() + "“ anlegen oder vorhandene wählen."
                            : "Bitte eine Zutat zuordnen oder die Positionsart ändern.");
                } else if (l.packageMissing()) {
                    add(PACKAGE_CONTENT_MISSING, l, "Gebinde ohne Inhaltsangabe. Bitte Anzahl × Inhalt eintragen.");
                } else if (l.conversionMissing()) {
                    add(CONVERSION_MISSING, l,
                            "Menge lässt sich nicht in die Basiseinheit der Zutat umrechnen. Bitte Umrechnungsregel eintragen.");
                }
                if ("LLM_PROPOSAL".equals(l.assignmentSource()) && l.ingredientId() != null) {
                    add(LLM_PROPOSAL, l, "Zuordnung vorgeschlagen, kein Alias vorhanden. Bitte bestätigen oder ändern.");
                }
                BigDecimal calcPrice = l.ingredientId() == null ? null : ctx.calculationPrices().get(l.ingredientId());
                if (calcPrice != null && calcPrice.signum() > 0 && l.normalizedPrice() != null) {
                    BigDecimal dev = l.normalizedPrice().divide(calcPrice, MC).subtract(BigDecimal.ONE);
                    if (dev.abs().compareTo(ctx.priceOutlierThreshold()) > 0) {
                        add(PRICE_OUTLIER, l, fmt(l.normalizedPrice(), 2) + " € je Basiseinheit statt Kalkulationspreis "
                                + fmt(calcPrice, 2) + " € (" + (dev.signum() > 0 ? "+" : "")
                                + dev.movePointRight(2).setScale(0, RoundingMode.HALF_UP) + " %).");
                    }
                }
            }
            if ("DISCOUNT".equals(l.kind()) && l.discountTargetId() != null && !l.discountTargetConfirmed()) {
                add(DISCOUNT_LINK_PROPOSED, l, "Zeilenrabatt wird mit Position " + positionOf(l.discountTargetId())
                        + " verrechnet. Bitte bestätigen.");
            }
            if ("DISCOUNT".equals(l.kind()) && l.discountTargetId() == null) {
                add(INVOICE_DISCOUNT_DISTRIBUTED, l, "Rechnungsrabatt wird anteilig auf die Warenpositionen mit "
                        + fmt(l.taxRate(), 0) + " % verteilt.");
            }
            if (!l.sourceVerified()) {
                add(SOURCE_NOT_VERIFIED, l, "Werte dieser Position wurden in der Quellzeile nicht gefunden.");
            }
            if ("CREDIT_NOTE".equals(h.documentType()) && l.goods() && l.originLineId() == null && !ctx.originMissing()) {
                add(ORIGIN_LINE_UNMATCHED, l, "Bitte die Ursprungsposition der Rechnung wählen.");
            }
        }

        void sums() {
            if (lines.isEmpty() && h.taxBreakdown().isEmpty()) {
                return;
            }
            boolean gross = h.receipt();
            Map<BigDecimal, List<DraftLine>> byRate = new TreeMap<>();
            for (DraftLine l : lines) {
                if (l.taxRate() != null) {
                    byRate.computeIfAbsent(l.taxRate().stripTrailingZeros(), k -> new ArrayList<>()).add(l);
                }
            }
            for (DraftHeader.TaxLine t : h.taxBreakdown()) {
                BigDecimal rate = t.rate().stripTrailingZeros();
                List<DraftLine> rl = byRate.getOrDefault(rate, List.of());
                BigDecimal sum = rl.stream().map(l -> gross ? l.grossTotalPrice() : l.netTotalPrice())
                        .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
                BigDecimal printed = gross ? t.net().add(t.tax()) : t.net();
                if (!lines.isEmpty() && sum.subtract(printed).abs().compareTo(CENT) > 0) {
                    add(SUM_MISMATCH, null, "Positionen " + fmt(rate, 0) + " % ergeben " + fmt(sum, 2) + ", gedruckt "
                            + (gross ? "brutto " : "netto ") + fmt(printed, 2) + ".");
                }
                BigDecimal calcTax = t.net().multiply(rate, MC).movePointLeft(2);
                BigDecimal dev = calcTax.subtract(t.tax()).abs();
                BigDecimal tol = HALF_CENT.multiply(BigDecimal.valueOf(Math.max(1, rl.size())));
                if (dev.compareTo(HALF_CENT) > 0) {
                    String msg = "Steuer " + fmt(rate, 0) + " %: " + fmt(t.net(), 2) + " × " + fmt(rate, 0) + " % = "
                            + fmt(calcTax.setScale(2, RoundingMode.HALF_UP), 2) + ", gedruckt " + fmt(t.tax(), 2) + ".";
                    add(dev.compareTo(tol) <= 0 ? TAX_ROUNDING_DEVIATION : TAX_MISMATCH, null,
                            msg + (dev.compareTo(tol) <= 0 ? " Rundungsdifferenz aus zeilenweiser Steuer." : ""));
                }
            }
            if (!h.taxBreakdown().isEmpty() && h.totalNet() != null) {
                BigDecimal net = h.taxBreakdown().stream().map(DraftHeader.TaxLine::net).reduce(BigDecimal.ZERO, BigDecimal::add);
                if (net.subtract(h.totalNet()).abs().compareTo(CENT) > 0) {
                    add(SUM_MISMATCH, null, "Steueraufstellung ergibt netto " + fmt(net, 2) + ", gedruckt " + fmt(h.totalNet(), 2) + ".");
                }
            }
            if (h.totalNet() != null && h.totalTax() != null && h.totalGross() != null
                    && h.totalNet().add(h.totalTax()).subtract(h.totalGross()).abs().compareTo(CENT) > 0) {
                add(GROSS_MISMATCH, null, "Netto " + fmt(h.totalNet(), 2) + " + Steuer " + fmt(h.totalTax(), 2)
                        + " ≠ Brutto " + fmt(h.totalGross(), 2) + ".");
            }
        }

        private Integer positionOf(Long lineId) {
            return lines.stream().filter(l -> l.id() == lineId).map(DraftLine::position).findFirst().orElse(null);
        }

        private void add(FindingCode code, DraftLine line, String message) {
            Long lineId = line == null ? null : line.id();
            boolean ack = ctx.acknowledgements().contains(new CheckContext.Acknowledgement(code, lineId));
            out.add(new Finding(code, code.severity(), lineId, line == null ? null : line.position(), message, ack));
        }

        private static boolean blank(String s) {
            return s == null || s.isBlank();
        }

        private static String fmt(BigDecimal v, int scale) {
            if (v == null) {
                return "–";
            }
            DecimalFormat f = new DecimalFormat(scale == 0 ? "#,##0.###" : "#,##0.00" + "#".repeat(Math.max(0, scale - 2)),
                    DecimalFormatSymbols.getInstance(Locale.GERMANY));
            return f.format(v);
        }
    }
}
