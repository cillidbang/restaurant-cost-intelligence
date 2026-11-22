package de.rci.checks;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;

/**
 * Kontext der Prüfung (FR-CHK-1). {@code calculationPrices}: Kalkulationspreis je Zutat;
 * {@code duplicateOfDocument}: anderer Beleg desselben Suppliers mit derselben Nummer (null = keiner oder
 * „keine Dublette“ entschieden); {@code originMissing}: Gutschrift ohne freigegebene Ursprungsrechnung.
 */
public record CheckContext(boolean newSupplier, boolean ibanChanged, Long duplicateOfDocument,
        Map<Long, BigDecimal> calculationPrices, BigDecimal priceOutlierThreshold, Set<Acknowledgement> acknowledgements,
        boolean originMissing) {

    public record Acknowledgement(FindingCode code, Long lineId) {
    }

    public static CheckContext empty() {
        return new CheckContext(false, false, null, Map.of(), new BigDecimal("0.30"), Set.of(), false);
    }
}
