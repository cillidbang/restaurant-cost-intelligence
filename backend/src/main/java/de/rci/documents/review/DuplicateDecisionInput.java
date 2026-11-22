package de.rci.documents.review;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Entscheidung zu DUPLICATE_INVOICE_NUMBER: DISCARD lehnt den Beleg ab, NOT_DUPLICATE hebt den Befund auf. */
public record DuplicateDecisionInput(@NotNull @Pattern(regexp = "DISCARD|NOT_DUPLICATE") String decision) {
}
