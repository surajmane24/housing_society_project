package com.hsp.common.limit;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.error.HspException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Counts the actions of a person or of a society and refuses the one too many (F-025 AC-8.9, 12.7, 12.8; B-004). */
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

    /**
     * Counts one request in a short transaction of its own, before the work of the request begins: it counts whatever comes of the work (B-004). The locks of the
     * limits are taken here, always in the given order, so requests at the same moment on any server take the last place once. Nothing is held during the work.
     *
     * @param limits all of the same action: first the one of the person, then the one of his society
     * @throws HspException as {@link #take}; with several limits reached, the one that lasts longest
     */
    public void takeAlone(UUID society, UUID member, List<ActionLimit> limits) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("takeAlone counts in a transaction of its own; call it outside one");
        }
        transactions.executeWithoutResult(status -> {
            limits.forEach(limit -> lock(society, member, limit));
            requireRoom(society, member, limits.toArray(ActionLimit[]::new));
            count(society, member, limits.getFirst());
        });
    }

    /**
     * For what is left out at the limit instead of refused (SEC-25): counts when there is room, under a lock of its own.
     *
     * @return the number of the place that was taken, 1 to {@code most}; empty: no room, nothing was counted
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public OptionalInt takeIfRoom(UUID society, UUID member, ActionLimit limit) {
        lock(society, member, limit);
        int used = newest(society, member, limit, limit.action(), clock.instant(), limit.most()).size();
        if (used >= limit.most()) {
            return OptionalInt.empty();
        }
        count(society, member, limit);
        return OptionalInt.of(used + 1);
    }

    /** Refuses when one of the limits is reached, without counting. With several, the time to try again is the one after which all have room. Same lock as {@link #take}. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void requireRoom(UUID society, UUID member, ActionLimit... limits) {
        Instant now = clock.instant();
        ActionLimit reached = null;
        long wait = 0;
        for (ActionLimit limit : limits) {
            List<Instant> times = newest(society, member, limit, limit.action(), now, limit.most());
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

    /**
     * Counts an action that was refused, and records it, in a transaction of its own (B-094): the transaction of the action was rolled back, and with it the place
     * it had taken. Several refusals at the same moment can go a little over the limit; the next action is refused then.
     */
    public void countRefused(UUID society, UUID member, ActionLimit limit, AuditAction action, Map<String, ?> detail) {
        transactions.executeWithoutResult(status -> {
            count(society, member, limit);
            audit.record(action, society, new AuditLog.Target("member", member), detail);
        });
    }

    /** Records that the limit was reached, once per window, so that repeated tries cannot fill the audit log. */
    private void noteRefusal(UUID society, UUID member, ActionLimit limit) {
        locks.lock("limit-noted:" + limit.noted() + ":" + (limit.ofSociety() ? society : member));
        Instant now = clock.instant();
        if (newest(society, member, limit, limit.noted(), now, 1).isEmpty()) {
            tries.add(society, member, limit.noted(), now);
            audit.record(limit.audit(), society, new AuditLog.Target("member", member), Map.of("most", limit.most(), "limit", limit.name()));
        }
    }

    private void lock(UUID society, UUID member, ActionLimit limit) {
        locks.lock("limit:" + limit.action() + ":" + (limit.ofSociety() ? society : member));
    }

    private List<Instant> newest(UUID society, UUID member, ActionLimit limit, String action, Instant now, int most) {
        Instant after = now.minus(limit.window());
        return limit.ofSociety() ? tries.newestOfSociety(society, action, after, most) : tries.newest(society, member, action, after, most);
    }
}
