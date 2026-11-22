package de.rci.shared;

/** Port: Einstellungsänderungen protokollieren (implementiert vom Modul {@code audit}). */
public interface SettingsAudit {

    void changed(String key, String before, String after);
}
