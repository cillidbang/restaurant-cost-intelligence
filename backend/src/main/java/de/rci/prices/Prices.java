package de.rci.prices;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Schnittstelle des Moduls {@code prices}. Wird bei der Freigabe synchron in deren Transaktion aufgerufen (ADR 0005). */
public interface Prices {

    /** Schreibt die Preisdatensätze einer freigegebenen Revision. Ein zweiter Aufruf für dieselbe Revision ist wirkungslos. */
    void record(long revisionId, List<PurchaseRecord> records);

    /** Markiert alle Preisdatensätze einer Revision als ersetzt (ADR 0001). */
    void supersede(long revisionId);

    /** Kalkulationspreis zum Stichtag; leer, wenn es für die Zutat noch keinen Preis gibt. */
    Optional<CalculationPrice> calculationPrice(long ingredientId, LocalDate date);

    Map<Long, CalculationPrice> calculationPrices(Collection<Long> ingredientIds, LocalDate date);

    /** Alle Preisdatensätze einer Zutat, neueste zuerst. */
    List<PricePoint> history(long ingredientId);

    /** Letzter Preis und Durchschnitt im Zeitraum je Supplier. */
    List<SupplierPrice> bySupplier(long ingredientId, LocalDate date);

    /** Normalisierter Preis des (nicht ersetzten) Preisdatensatzes einer Belegposition, z. B. für Retouren. */
    Optional<java.math.BigDecimal> normalizedPriceOfLine(long lineItemId);

    int windowDays();
}
