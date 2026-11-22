package de.rci.suppliers;

import java.util.List;
import java.util.Optional;

/** Schnittstelle des Moduls {@code suppliers}: Stammdaten, Erkennung, Zusammenführen (Ticket #16). */
public interface Suppliers {

    /** Mindestähnlichkeit des normalisierten Namens für einen Treffer. */
    double NAME_THRESHOLD = 0.9;

    SupplierView create(SupplierInput input);

    SupplierView update(long id, SupplierInput input);

    SupplierView get(long id);

    Optional<SupplierView> find(long id);

    List<SupplierView> list(String text);

    /** Führt {@code sourceId} in {@code targetId} zusammen; die Quelle wird danach gelöscht. */
    SupplierView merge(long sourceId, long targetId);

    /** Erkennung in der Reihenfolge USt-IdNr. → IBAN → Name (≥ {@link #NAME_THRESHOLD}). */
    Identification identify(String vatId, String iban, String name);

    /** Fügt dem Supplier eine IBAN hinzu (bestätigt in der Prüfansicht). */
    void addIban(long id, String iban);
}
