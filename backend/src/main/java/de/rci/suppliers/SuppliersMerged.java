package de.rci.suppliers;

/**
 * Event beim Zusammenführen: {@code sourceId} geht in {@code targetId} auf. Wird synchron in der Transaktion
 * des Zusammenführens zugestellt; Module mit Supplier-Verweisen (Belege, Aliase, Preise) hängen sie dabei um.
 */
public record SuppliersMerged(long sourceId, long targetId) {
}
