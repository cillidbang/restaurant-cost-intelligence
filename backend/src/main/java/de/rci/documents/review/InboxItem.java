package de.rci.documents.review;

import de.rci.documents.DocumentSummary;

/** Eintrag der Eingangsliste mit offenen Befunden. */
public record InboxItem(DocumentSummary document, int blocking, int unseenWarnings) {
}
