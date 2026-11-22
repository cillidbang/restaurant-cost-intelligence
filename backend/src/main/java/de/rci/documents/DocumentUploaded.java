package de.rci.documents;

/** Event: ein neuer Beleg wurde angelegt und wartet auf Verarbeitung. */
public record DocumentUploaded(long documentId, String fileSha256) {
}
