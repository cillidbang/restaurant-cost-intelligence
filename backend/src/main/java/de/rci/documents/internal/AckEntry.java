package de.rci.documents.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.time.Instant;

@Embeddable
class AckEntry {

    String code;

    @Column(name = "line_item_id")
    Long lineItemId;

    String kind;

    Instant at;

    protected AckEntry() {
    }

    AckEntry(String code, Long lineItemId, String kind, Instant at) {
        this.code = code;
        this.lineItemId = lineItemId;
        this.kind = kind;
        this.at = at;
    }
}
