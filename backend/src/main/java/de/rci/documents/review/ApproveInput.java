package de.rci.documents.review;

/** {@code confirmUnseenWarnings}: ungesehene Warnungen bei der Freigabe als gesehen bestätigen (FR-UI-8). */
public record ApproveInput(boolean confirmUnseenWarnings) {
}
