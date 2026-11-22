package de.rci.files;

import java.time.Instant;

/** Metadaten einer abgelegten Originaldatei; {@code sha256} ist der Schlüssel. */
public record StoredFile(String sha256, String originalName, String mediaType, long size, Instant uploadedAt) {
}
