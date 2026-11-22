package de.rci.matching;

import java.util.List;

/** Schnittstelle des Moduls {@code matching} (Stufe B, ADR 0004): Alias-Lookup, danach LLM-Vorschlag. */
public interface Matching {

    /**
     * Vorschläge je Position; Positionen ohne Ergebnis fehlen in der Liste. Ohne bekannten Supplier
     * ({@code supplierId == null}) gibt es keine Aliase, wohl aber LLM-Vorschläge.
     */
    List<Match> match(Long supplierId, List<LineToMatch> lines);

    /** Nur Aliase, ohne Sprachmodell – für interaktive Aktionen in der Prüfansicht. */
    List<Match> aliasesOnly(long supplierId, List<LineToMatch> lines);
}
