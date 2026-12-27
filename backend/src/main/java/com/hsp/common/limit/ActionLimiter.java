package com.hsp.common.limit;

import com.hsp.common.audit.AuditLog;
import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Counts the actions of a person and refuses the one too many (F-025 AC-8.9, 12.7). */
@Service
public class ActionLimiter {

    private final ActionTries tries;
    private final AuditLog audit;
    private final AdvisoryLock locks;
    private final Clock clock;

    public ActionLimiter(ActionTries tries, AuditLog audit, AdvisoryLock locks, Clock clock) {
        this.tries = tries;
        this.audit = audit;
        this.locks = locks;
        this.clock = clock;
    }

    /**
     * Counts one action in the transaction of the action: when that is rolled back, nothing was counted. The caller holds a lock under which no
     * second action of the same person can run.
     *
     * @throws HspException {@code RATE_LIMITED} with {@code limit} and {@code retryAfterSeconds}; call {@link #noteRefusal} after the rollback
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void take(UUID society, UUID member, ActionLimit limit) {
        Instant now = clock.instant();
        List<Instant> times = tries.newest(society, member, limit.action(), now.minus(limit.window()), limit.most());
        if (times.size() >= limit.most()) {
            long wait = Duration.between(now, times.getLast().plus(limit.window())).toSeconds() + 1;
            throw new HspException(ErrorCode.RATE_LIMITED, "Limit " + limit.name() + " reached").withDetail("error.RATE_LIMITED." + limit.name())
                    .with("limit", limit.name()).with("retryAfterSeconds", wait);
        }
        tries.add(society, member, limit.action(), now);
    }

    /** Whether the exception is the refusal of this limit. */
    public static boolean refusedBy(HspException e, ActionLimit limit) {
        return e.code() == ErrorCode.RATE_LIMITED && limit.name().equals(e.properties().get("limit"));
    }

    /** Records that the limit was reached, once per window, so that repeated tries cannot fill the audit log. In a transaction of its own. */
    @Transactional
    public void noteRefusal(UUID society, UUID member, ActionLimit limit) {
        locks.lock("limit-noted:" + limit.action() + ":" + member);
        Instant now = clock.instant();
        if (tries.newest(society, member, limit.noted(), now.minus(limit.window()), 1).isEmpty()) {
            tries.add(society, member, limit.noted(), now);
            audit.record(limit.audit(), society, new AuditLog.Target("member", member), Map.of("most", limit.most()));
        }
    }
}
