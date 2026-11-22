package de.rci.audit;

import java.util.List;

/**
 * Schnittstelle des Änderungsprotokolls. Einträge werden nur angehängt, nie geändert oder gelöscht.
 * Läuft in der Transaktion des Aufrufers, damit Änderung und Protokoll gemeinsam festgeschrieben werden.
 */
public interface AuditLog {

    /** Protokolliert eine Änderung. {@code before} und {@code after} werden als JSON gespeichert und dürfen null sein. */
    void record(String action, String objectType, Object objectId, Object before, Object after, Actor actor,
            String reason);

    default void record(String action, String objectType, Object objectId, Object before, Object after,
            Actor actor) {
        record(action, objectType, objectId, before, after, actor, null);
    }

    /** Neueste Einträge zuerst; {@code objectType}/{@code objectId}/{@code action} filtern, wenn nicht null. */
    List<AuditEntry> find(String objectType, String objectId, String action, int limit);
}
