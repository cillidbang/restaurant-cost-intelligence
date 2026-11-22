package de.rci.documents.review;

/** Supplier des Belegs festlegen: vorhandenen wählen ({@code supplierId}) oder aus dem Belegkopf anlegen ({@code create}). */
public record SupplierChoiceInput(Long supplierId, boolean create) {
}
