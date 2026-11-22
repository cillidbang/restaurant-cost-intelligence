package de.rci.audit.internal;

import de.rci.audit.Actor;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Immutable
@Table(name = "audit_event")
class AuditEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(nullable = false)
    Instant at;

    @Column(nullable = false)
    String action;

    @Column(name = "object_type", nullable = false)
    String objectType;

    @Column(name = "object_id")
    String objectId;

    @JdbcTypeCode(SqlTypes.JSON)
    String before;

    @JdbcTypeCode(SqlTypes.JSON)
    String after;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    Actor actor;

    String reason;

    protected AuditEvent() {
    }

    AuditEvent(Instant at, String action, String objectType, String objectId, String before, String after,
            Actor actor, String reason) {
        this.at = at;
        this.action = action;
        this.objectType = objectType;
        this.objectId = objectId;
        this.before = before;
        this.after = after;
        this.actor = actor;
        this.reason = reason;
    }
}
