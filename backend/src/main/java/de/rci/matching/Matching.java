package de.rci.matching;

import java.util.List;

/** Schnittstelle des Moduls {@code matching} (Stufe B, ADR 0004): Alias-Lookup, danach LLM-Vorschlag. */
public interface Matching {

    /** Vorschläge je Position; Positionen ohne Ergebnis fehlen in der Liste. */
    List<Match> match(long supplierId, List<LineToMatch> lines);
}
