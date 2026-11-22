package de.rci.prices;

import java.util.List;

/** Schnittstelle des Moduls {@code prices}. Wird bei der Freigabe synchron in deren Transaktion aufgerufen (ADR 0005). */
public interface Prices {

    /** Schreibt die Preisdatensätze einer freigegebenen Revision. Ein zweiter Aufruf für dieselbe Revision ist wirkungslos. */
    void record(long revisionId, List<PurchaseRecord> records);

    /** Markiert alle Preisdatensätze einer Revision als ersetzt (ADR 0001). */
    void supersede(long revisionId);
}
