package de.rci.audit.internal;

import de.rci.audit.Actor;
import de.rci.audit.AuditLog;
import de.rci.shared.SettingsAudit;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
class AuditSettingsListener implements SettingsAudit {

    private final AuditLog auditLog;

    AuditSettingsListener(AuditLog auditLog) {
        this.auditLog = auditLog;
    }

    @Override
    public void changed(String key, String before, String after) {
        auditLog.record("SETTING_CHANGED", "Setting", key, Map.of("value", String.valueOf(before)),
                Map.of("value", String.valueOf(after)), Actor.USER);
    }
}
