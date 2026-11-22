package de.rci.documents.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/** Tolerantes Lesen der Strings aus dem Zwischenformat; Unlesbares wird null (fällt dann als Befund auf). */
final class Decimals {

    private Decimals() {
    }

    static BigDecimal dec(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        String v = s.strip().replace(" ", "").replace("€", "");
        if (v.matches("-?\\d{1,3}(\\.\\d{3})*,\\d+")) {
            v = v.replace(".", "").replace(',', '.');
        } else if (v.matches("-?\\d+,\\d+")) {
            v = v.replace(',', '.');
        }
        try {
            return new BigDecimal(v);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static LocalDate date(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        try {
            if (s.matches("\\d{1,2}\\.\\d{1,2}\\.\\d{4}")) {
                String[] p = s.split("\\.");
                return LocalDate.of(Integer.parseInt(p[2]), Integer.parseInt(p[1]), Integer.parseInt(p[0]));
            }
            return LocalDate.parse(s.strip());
        } catch (DateTimeParseException | NumberFormatException e) {
            return null;
        }
    }
}
