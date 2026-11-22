package de.rci.documents;

import java.time.LocalDate;
import java.util.Set;

/** Suchkriterien für das Belegarchiv (FR-UI-10); null bzw. leer = kein Filter. */
public record DocumentQuery(Set<DocumentStatus> statuses, String text, LocalDate from, LocalDate to) {

    public static DocumentQuery all() {
        return new DocumentQuery(Set.of(), null, null, null);
    }
}
