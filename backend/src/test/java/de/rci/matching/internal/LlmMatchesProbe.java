package de.rci.matching.internal;

/** Macht das paketinterne Antwortschema der Zuordnung für Adaptertests zugänglich. */
public final class LlmMatchesProbe {

    private LlmMatchesProbe() {
    }

    @SuppressWarnings("unchecked")
    public static <T> Class<T> type() {
        return (Class<T>) (Class<?>) LlmMatches.class;
    }
}
