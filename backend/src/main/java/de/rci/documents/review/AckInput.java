package de.rci.documents.review;

import de.rci.checks.FindingCode;
import jakarta.validation.constraints.NotNull;

/** Bestätigt einen Befund (z. B. „gedruckter Betrag gilt“, „Preis stimmt“, Warnung gesehen). */
public record AckInput(@NotNull FindingCode code, Long lineId) {
}
