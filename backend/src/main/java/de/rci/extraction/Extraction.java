package de.rci.extraction;

import de.rci.files.StoredFile;

/** Schnittstelle des Moduls {@code extraction}: liest einen Beleg in das Zwischenformat. */
public interface Extraction {

    /**
     * @throws TransientExtractionException bei vorübergehenden Fehlern (wird wiederholt)
     * @throws ExtractionFailedException wenn die Datei nicht lesbar ist
     */
    ExtractionResult extract(StoredFile file, byte[] content);
}
