package de.rci.extraction;

import de.rci.files.StoredFile;

/** Schnittstelle des Moduls {@code extraction}: liest einen Beleg in das Zwischenformat. */
public interface Extraction {

    /**
     * @throws TransientExtractionException bei vorübergehenden Fehlern (wird wiederholt)
     * @throws ExtractionFailedException wenn die Datei nicht lesbar ist
     */
    ExtractionResult extract(StoredFile file, byte[] content);

    /**
     * Seite eines Belegs als PNG (für den Ausschnitt in der Prüfansicht). PDF-Seiten werden mit 110 dpi gerendert,
     * Bilder unverändert geliefert; die Lage einer Position wird im Frontend auf die Bildgröße skaliert.
     */
    byte[] pageImage(StoredFile file, byte[] content, int page);
}
