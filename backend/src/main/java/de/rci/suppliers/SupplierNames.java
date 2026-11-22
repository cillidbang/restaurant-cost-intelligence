package de.rci.suppliers;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Normalisierung von Supplier-Namen und Kennungen für die Erkennung (FR-MAT-1). */
public final class SupplierNames {

    private static final Pattern LEGAL_FORMS = Pattern.compile(
            "\\b(gmbh|mbh|co|kg|ohg|ag|ug|gbr|ek|e k|ev|kgaa|se|ltd|inc|haftungsbeschränkt|haftungsbeschraenkt)\\b",
            Pattern.UNICODE_CHARACTER_CLASS);

    private SupplierNames() {
    }

    /** Kleinschreibung, Rechtsform und Satzzeichen entfernt, Leerzeichen vereinheitlicht. */
    public static String normalize(String name) {
        if (name == null) {
            return "";
        }
        String s = Normalizer.normalize(name, Normalizer.Form.NFC).toLowerCase(Locale.GERMAN)
                .replace("&", " ").replace("+", " ");
        s = s.replaceAll("[^\\p{L}\\p{N} ]", " ").replaceAll("\\s+", " ").trim();
        s = LEGAL_FORMS.matcher(s).replaceAll(" ");
        return s.replaceAll("\\s+", " ").trim();
    }

    /** IBAN bzw. USt-IdNr. ohne Leerzeichen, in Großbuchstaben; null bleibt null. */
    public static String compact(String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        return id.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
    }

    /** Ähnlichkeit 0…1 auf Basis der Levenshtein-Distanz. */
    public static double similarity(String a, String b) {
        if (a.equals(b)) {
            return 1.0;
        }
        int max = Math.max(a.length(), b.length());
        return max == 0 ? 1.0 : 1.0 - (double) levenshtein(a, b) / max;
    }

    private static int levenshtein(String a, String b) {
        int[] prev = new int[b.length() + 1];
        int[] cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            prev[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] t = prev;
            prev = cur;
            cur = t;
        }
        return prev[b.length()];
    }
}
