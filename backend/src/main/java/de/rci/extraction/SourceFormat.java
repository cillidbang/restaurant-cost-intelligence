package de.rci.extraction;

/** Woher die Belegdaten stammen (FR-EXT-1). */
public enum SourceFormat {
    /** ZUGFeRD/Factur-X/XRechnung (CII) mit Positionen – ohne LLM. */
    XML,
    /** Factur-X MINIMUM/BASIC WL: Kopf und Summen aus XML, Positionen aus dem sichtbaren Dokument. */
    XML_HEADER_ONLY,
    TEXT_PDF,
    SCAN,
    PHOTO
}
