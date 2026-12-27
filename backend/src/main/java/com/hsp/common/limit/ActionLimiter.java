package com.hsp.common.limit;

import com.hsp.common.audit.AuditLog;
import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.error.HspException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** Counts the actions of a person and refuses the one too many (F-025 AC-8.9, 12.7, 12.8). */
@Service
public class ActionLimiter {

    private final ActionTries tries;
    private final AuditLog audit;
    private final AdvisoryLock locks;
    private final Clock clock;
    private final TransactionTemplate transactions;

    public ActionLimiter(ActionTries tries, AuditLog audit, AdvisoryLock locks, Clock clock, PlatformTransactionManager transactions) {
        this.tries = tries;
        this.audit = audit;
        this.locks = locks;
        this.clock = clock;
        this.transactions = new TransactionTemplate(transactions);
    }

    /**
     * Counts one action in the transaction of the action: when that is rolled back, nothing was counted. The caller holds a lock under which no
     * second action of the same person can run.
     *
     * @throws HspException {@code RATE_LIMITED} with {@code limit} and {@code retryAfterSeconds}; it is recorded once per window after the rollback
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void take(UUID society, UUID member, ActionLimit limit) {
        requireRoom(society, member, limit);
        count(society, member, limit);
    }

    /** Refuses when one of the limits is reached, without counting. With several, the time to try again is the one after which all have room. Same lock as {@link #take}. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void requireRoom(UUID society, UUID member, ActionLimit... limits) {
        Instant now = clock.instant();
        ActionLimit reached = null;
        long wait = 0;
        for (ActionLimit limit : limits) {
            List<Instant> times = tries.newest(society, member, limit.action(), now.minus(limit.window()), limit.most());
            if (times.size() >= limit.most()) {
                long untilRoom = Duration.between(now, times.getLast().plus(limit.window())).toSeconds() + 1;
                if (untilRoom > wait) {
                    reached = limit;
                    wait = untilRoom;
                }
            }
        }
        if (reached != null) {
            ActionLimit limit = reached;
            throw new ActionLimitReached(limit, wait, () -> transactions.executeWithoutResult(status -> noteRefusal(society, member, limit)));
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void count(UUID society, UUID member, ActionLimit limit) {
        tries.add(society, member, limit.action(), clock.instant());
    }

    /** Records that the limit was reached, once per window, so that repeated tries cannot fill the audit log. */
    private void noteRefusal(UUID society, UUID member, ActionLimit limit) {
        locks.lock("limit-noted:" + limit.noted() + ":" + member);
        Instant now = clock.instant();
        if (tries.newest(society, member, limit.noted(), now.minus(limit.window()), 1).isEmpty()) {
            tries.add(society, member, limit.noted(), now);
            audit.record(limit.audit(), society, new AuditLog.Target("member", member), Map.of("most", limit.most()));
        }
    }
}
