package de.rci.extraction;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Regeln für Wege ohne LLM (XML): Positionsart aus der Bezeichnung vorschlagen und Gebindeangaben aus der
 * Bezeichnung lesen. Bestätigt wird beides in der Prüfung; bestätigte Gebinde speichert der Alias.
 */
public final class LineHeuristics {

    private static final Pattern MULTI = Pattern.compile(
            "(\\d{1,3})\\s*[x×]\\s*(\\d+(?:[.,]\\d+)?)\\s*(kg|g|gr|l|ltr|ml|cl)?\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern SINGLE = Pattern.compile("(?<![\\dx×,.])(\\d+(?:[.,]\\d+)?)\\s*(kg|g|gr|l|ltr|ml|cl)\\b",
            Pattern.CASE_INSENSITIVE);

    private LineHeuristics() {
    }

    public record Package(String count, String content, String unit) {
    }

    /** Positionsart aus Bezeichnung und Vorzeichen des Betrags. */
    public static String kind(String description, BigDecimal total) {
        String d = description == null ? "" : description.toLowerCase(Locale.GERMAN);
        boolean negative = total != null && total.signum() < 0;
        if (d.contains("leergut") || (negative && d.contains("pfand"))) {
            return "DEPOSIT_RETURN";
        }
        if (d.contains("pfand")) {
            return "DEPOSIT";
        }
        if (negative || d.matches(".*\\b(rabatt|nachlass|skonto|bonus)\\b.*")) {
            return "DISCOUNT";
        }
        if (d.matches(".*\\b(fracht|versand|zuschlag|mindermenge\\w*|maut|liefer(pauschale|gebühr|kosten)|porto)\\b.*")) {
            return "FEE";
        }
        return "GOODS";
    }

    /** Gebinde aus der Bezeichnung, z. B. „KRT 6X1L“ → 6 × 1 l, „20x0,5“ → 20 × 0,5 l, „Feta 900g“ → 1 × 0,9 kg. */
    public static Optional<Package> packageOf(String description) {
        if (description == null) {
            return Optional.empty();
        }
        Matcher m = MULTI.matcher(description);
        if (m.find()) {
            String content = m.group(2).replace(',', '.');
            String unit = m.group(3);
            if (unit == null) {
                // Getränkehandel druckt oft nur „20x0,5“: Gebindegrößen bis 2 gelten als Liter.
                BigDecimal c = new BigDecimal(content);
                if (c.compareTo(new BigDecimal("2")) > 0) {
                    return Optional.empty();
                }
                unit = "l";
            }
            return Optional.of(normalized(m.group(1), content, unit));
        }
        Matcher s = SINGLE.matcher(description);
        if (s.find()) {
            return Optional.of(normalized("1", s.group(1).replace(',', '.'), s.group(2)));
        }
        return Optional.empty();
    }

    private static Package normalized(String count, String content, String unit) {
        String u = unit.toLowerCase(Locale.ROOT);
        BigDecimal c = new BigDecimal(content);
        return switch (u) {
            case "gr", "g" -> c.compareTo(new BigDecimal("1000")) >= 0
                    ? new Package(count, c.movePointLeft(3).stripTrailingZeros().toPlainString(), "kg")
                    : new Package(count, c.stripTrailingZeros().toPlainString(), "g");
            case "cl" -> new Package(count, c.movePointLeft(2).stripTrailingZeros().toPlainString(), "l");
            case "ltr" -> new Package(count, c.stripTrailingZeros().toPlainString(), "l");
            default -> new Package(count, c.stripTrailingZeros().toPlainString(), u);
        };
    }
}
