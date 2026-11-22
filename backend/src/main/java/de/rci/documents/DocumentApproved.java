package de.rci.documents;

/** Event: ein Beleg wurde freigegeben (z. B. löst sich dann ORIGIN_MISSING an wartenden Gutschriften). */
public record DocumentApproved(long documentId, Long supplierId, String documentType, String documentNumber) {
}
