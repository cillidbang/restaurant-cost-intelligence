package de.rci.audit.internal;

import de.rci.audit.Actor;
import de.rci.audit.AuditEntry;
import de.rci.audit.AuditLog;
import java.time.Clock;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
class JpaAuditLog implements AuditLog {

    private final AuditEventRepository repository;
    private final ObjectMapper json;
    private final Clock clock;

    JpaAuditLog(AuditEventRepository repository, ObjectMapper json, Clock clock) {
        this.repository = repository;
        this.json = json;
        this.clock = clock;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public void record(String action, String objectType, Object objectId, Object before, Object after, Actor actor,
            String reason) {
        repository.save(new AuditEvent(clock.instant(), action, objectType,
                objectId == null ? null : objectId.toString(), toJson(before), toJson(after), actor, reason));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AuditEntry> find(String objectType, String objectId, String action, int limit) {
        return repository.search(objectType, objectId, action, Limit.of(Math.clamp(limit, 1, 1000))).stream()
                .map(e -> new AuditEntry(e.id, e.at, e.action, e.objectType, e.objectId, e.before, e.after, e.actor,
                        e.reason))
                .toList();
    }

    private String toJson(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof String s && (s.startsWith("{") || s.startsWith("["))) {
            return s;
        }
        return json.writeValueAsString(value);
    }
}
