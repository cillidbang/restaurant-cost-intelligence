package de.rci.shared;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Systemeinstellungen (Spezifikation § 5 Settings), in der Oberfläche änderbar ohne Neustart. Jedes Modul liest nur
 * seine eigenen Schlüssel; Standardwerte kommen aus der Konfiguration ({@code rci.*}).
 */
public interface Settings {

    String AUTO_APPROVAL = "autoApprovalEnabled";
    String PRICE_WINDOW_DAYS = "priceWindowDays";
    String TARGET_COST_RATIO = "targetCostRatio";
    String PRICE_OUTLIER_THRESHOLD = "priceOutlierThreshold";

    boolean autoApprovalEnabled();

    int priceWindowDays();

    BigDecimal targetCostRatio();

    BigDecimal priceOutlierThreshold();

    /** Alle Einstellungen mit aktuellem Wert (als Text). */
    Map<String, String> all();

    /** Ändert eine Einstellung; prüft Schlüssel und Wertebereich. */
    Map<String, String> update(String key, String value);
}
