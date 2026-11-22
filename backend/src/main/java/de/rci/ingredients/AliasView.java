package de.rci.ingredients;

/** Bestätigte Zuordnung einer Supplier-Artikelbezeichnung zu einer Zutat (Glossar: Alias). */
public record AliasView(long id, long supplierId, String articleNumber, String description, long ingredientId,
        PackageDefinition packageDefinition) {
}
