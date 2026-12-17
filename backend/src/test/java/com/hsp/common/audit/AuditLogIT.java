package com.hsp.common.audit;

import com.hsp.common.testsupport.OwnerJdbc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.security.OperatorAuthentication;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionTemplate;

/** BR-13: the audit log is append-only; the actor is the operator or the system. Also the advisory lock rule. */
class AuditLogIT extends AbstractIntegrationTest {

    @Autowired AuditLog audit;
    @Autowired AdvisoryLock lock;
    JdbcTemplate jdbc = OwnerJdbc.template();
    @Autowired TransactionTemplate tx;

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void anEventIsStoredWithActorTargetAndDetail() {
        UUID society = UUID.randomUUID();
        UUID target = UUID.randomUUID();
        SecurityContextHolder.getContext().setAuthentication(new OperatorAuthentication());
        audit.record(AuditAction.SETUP, society, new AuditLog.Target("society", target), Map.of("name", "Test"));
        Map<String, Object> row = jdbc.queryForMap("select * from audit_log where target_id = ?", target);
        assertThat(row).containsEntry("actor", "operator").containsEntry("action", "SETUP").containsEntry("target_type", "society");
        assertThat(row.get("detail").toString()).contains("Test");
    }

    @Test
    void withoutAnyoneLoggedInTheActorIsSystem() {
        UUID target = UUID.randomUUID();
        audit.record(AuditAction.LOGIN_FAILED, null, new AuditLog.Target("person", target), null);
        assertThat(jdbc.queryForObject("select actor from audit_log where target_id = ?", String.class, target)).isEqualTo("system");
    }

    @Test
    void theLogCannotBeChangedOrDeleted() {
        UUID target = UUID.randomUUID();
        audit.record(AuditAction.LOGIN, null, new AuditLog.Target("person", target), null);
        assertThatThrownBy(() -> jdbc.update("update audit_log set actor = 'x' where target_id = ?", target))
                .hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.update("delete from audit_log where target_id = ?", target))
                .hasMessageContaining("append-only");
        assertThat(jdbc.queryForObject("select count(*) from audit_log where target_id = ?", Integer.class, target)).isEqualTo(1);
    }

    @Test
    void anAdvisoryLockNeedsATransactionAndWorksInsideOne() {
        assertThatThrownBy(() -> lock.lock("k")).isInstanceOf(IllegalStateException.class);
        tx.executeWithoutResult(s -> {
            lock.lock("k");
            lock.lock("k");
        });
    }
}
