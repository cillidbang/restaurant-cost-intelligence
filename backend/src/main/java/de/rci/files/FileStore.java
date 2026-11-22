package de.rci.files;

import java.util.Optional;

/**
 * Seam für die Originaldateien. Dateien sind unveränderlich und werden nie gelöscht; dieselben Bytes
 * ergeben denselben Schlüssel. Zwei Adapter: Dateisystem (Betrieb) und Arbeitsspeicher (Tests).
 */
public interface FileStore {

    /** Legt die Bytes ab, falls noch nicht vorhanden, und liefert die Metadaten (bei vorhandenem Hash die ursprünglichen). */
    StoredFile store(byte[] content, String originalName, String mediaType);

    Optional<StoredFile> find(String sha256);

    /** Liest den Inhalt; wirft {@link de.rci.shared.NotFoundException}, wenn der Hash unbekannt ist. */
    byte[] read(String sha256);

    /** SHA-256 als Kleinbuchstaben-Hex. */
    static String sha256(byte[] content) {
        try {
            return java.util.HexFormat.of()
                    .formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(content));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
