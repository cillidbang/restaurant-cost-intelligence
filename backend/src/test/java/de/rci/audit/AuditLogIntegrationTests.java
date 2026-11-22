package de.rci.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.rci.TestcontainersConfiguration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class AuditLogIntegrationTests {

    @Autowired
    AuditLog auditLog;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void recordsAndFindsEntriesNewestFirst() {
        auditLog.record("TEST_CREATED", "TestObject", 42, null, Map.of("name", "A"), Actor.USER);
        auditLog.record("TEST_CHANGED", "TestObject", 42, Map.of("name", "A"), Map.of("name", "B"), Actor.SYSTEM,
                "weil");

        var entries = auditLog.find("TestObject", "42", null, 10);

        assertThat(entries).extracting(AuditEntry::action).containsExactly("TEST_CHANGED", "TEST_CREATED");
        assertThat(entries.getFirst().after()).contains("\"B\"");
        assertThat(entries.getFirst().reason()).isEqualTo("weil");
    }

    @Test
    void entriesCannotBeChangedOrDeleted() {
        auditLog.record("TEST_CREATED", "Immutable", 1, null, null, Actor.USER);

        assertThatThrownBy(() -> jdbc.update("update audit_event set action = 'X' where object_type = 'Immutable'"))
                .hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.update("delete from audit_event where object_type = 'Immutable'"))
                .hasMessageContaining("append-only");
    }
}
