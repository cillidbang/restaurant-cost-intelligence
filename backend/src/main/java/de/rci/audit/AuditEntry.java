package de.rci.audit;

import java.time.Instant;

/** Ein Eintrag des Änderungsprotokolls; {@code before}/{@code after} sind JSON. */
public record AuditEntry(long id, Instant at, String action, String objectType, String objectId,
        String before, String after, Actor actor, String reason) {
}
