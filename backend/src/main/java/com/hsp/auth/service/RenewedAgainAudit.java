package com.hsp.auth.service;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.limit.ActionLimit;
import com.hsp.common.limit.ActionLimiter;
import com.hsp.common.limit.LimitProperties;
import com.hsp.common.tenancy.SocietyContext;
import java.util.HashMap;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The record that a renewal token was used again ({@code SESSION_RENEWED_AGAIN}), at most so many in an hour for one person over all his sessions (SEC-25, B-004):
 * the audit log is append-only, so nobody may be able to fill it. The count needs the society of the person, which a renewal only knows after it has read the session;
 * so this runs after the transaction of the renewal, in its own.
 */
@Component
class RenewedAgainAudit {

    private static final Logger log = LoggerFactory.getLogger(RenewedAgainAudit.class);

    /** One use to record; {@code last}: the last one this session may write in this hour. */
    record Use(UUID societyId, UUID memberId, UUID personId, Map<String, Object> detail, boolean last) {}

    private final ActionLimiter limiter;
    private final AuditLog audit;
    private final TransactionTemplate tx;
    private final ActionLimit perPerson;

    RenewedAgainAudit(ActionLimiter limiter, AuditLog audit, TransactionTemplate tx, LimitProperties limits) {
        this.limiter = limiter;
        this.audit = audit;
        this.tx = tx;
        var figures = limits.of("session-renewed-again");
        this.perPerson = new ActionLimit("session-renewed-again", "RENEWED_AGAIN", null, null, figures.person(), figures.personWindow());
    }

    /** Never fails the renewal: that one is saved already, and the client needs its new token. */
    void record(Use use) {
        try {
            SocietyContext.runAs(use.societyId(), () -> tx.executeWithoutResult(status -> write(use)));
        } catch (RuntimeException e) {
            log.error("The record of a renewal token that was used again could not be written ({})", e.getClass().getSimpleName());
        }
    }

    private void write(Use use) {
        OptionalInt number = limiter.takeIfRoom(use.societyId(), use.memberId(), perPerson);
        if (number.isEmpty()) {
            return;
        }
        Map<String, Object> row = new HashMap<>(use.detail());
        if (use.last() || number.getAsInt() == perPerson.most()) {
            row.put("capped", true);
        }
        audit.record(AuditAction.SESSION_RENEWED_AGAIN, use.societyId(), new AuditLog.Target("member", use.memberId()), row, use.personId().toString());
    }
}
