package de.rci.audit.internal;

import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface AuditEventRepository extends JpaRepository<AuditEvent, Long> {

    @Query("""
            select e from AuditEvent e
            where (:objectType is null or e.objectType = :objectType)
              and (:objectId is null or e.objectId = :objectId)
              and (:action is null or e.action = :action)
            order by e.id desc""")
    List<AuditEvent> search(String objectType, String objectId, String action, Limit limit);
}
