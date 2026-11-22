package de.rci.documents;

import de.rci.files.StoredFile;
import java.util.List;

/** Schnittstelle des Moduls {@code documents} für Upload und Archiv. Weitere Operationen folgen mit Schnitt 4. */
public interface Documents {

    /** Legt je Datei einen Beleg an; Dubletten (gleicher SHA-256) und unbekannte Dateitypen werden abgelehnt. */
    List<UploadResult> upload(List<Upload> files);

    List<DocumentSummary> find(DocumentQuery query);

    DocumentSummary get(long id);

    /** Originaldatei eines Belegs. */
    StoredFile file(long id);

    byte[] content(long id);

    record Upload(String fileName, byte[] content) {
    }
}
