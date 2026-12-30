package com.hsp.people.service;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.limit.ActionLimit;
import com.hsp.common.limit.ActionLimiter;
import com.hsp.common.security.CurrentUser;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * F-025 AC-12.7 (B-014): so many administrative actions on people in one hour by one Society Admin: invites (also from the flat screens), renewed
 * invites, changed numbers and changed addresses, counted together. Reading, roles and deactivation are not limited, so an admin at the limit can
 * still run his society and still close an access. The import has its own limits and is not counted.
 *
 * <p>B-094: a try that is refused because of the data that is there already counts, too, and leaves a record: otherwise an admin could ask about any number of
 * people without a limit. A mistake in the request (format, old version) is not counted.
 *
 * <p>B-116 (D-44): a request of the flat screens can name several new people. Every one whose number was looked at counts as one action, whatever becomes of the
 * request: {@link #takeOnFlat} instead of {@link #take}, and the request runs inside {@link #countingWhatWasLookedAt}. What a roll-back took away is counted again
 * only when the transaction has ended and its connection is back: a request never waits for a second connection while it holds one.
 */
@Component
public class PeopleAdminLimit {

    /** What was tried, for the record. */
    public enum Kind { INVITE, NUMBER, ADDRESS }

    /** The refusals that say something about other people. */
    private static final Set<ErrorCode> COUNTED = Set.of(ErrorCode.MOBILE_IN_USE, ErrorCode.MOBILE_NOT_AVAILABLE, ErrorCode.EMAIL_SHARE_LIMIT,
            ErrorCode.EMAIL_COMMITTEE_SHARED);

    private static final Logger log = LoggerFactory.getLogger(PeopleAdminLimit.class);

    private final ActionLimiter limiter;
    private final ActionLimit limit;
    private final TransactionTemplate transactions;
    /** The transactions of the running request that ended without a commit; null outside {@link #countingWhatWasLookedAt}. */
    private final ThreadLocal<List<LookedAt>> undone = new ThreadLocal<>();

    public PeopleAdminLimit(ActionLimiter limiter, @Value("${hsp.people.admin-actions-per-hour:50}") int most, PlatformTransactionManager transactions) {
        this.limiter = limiter;
        this.transactions = new TransactionTemplate(transactions);
        this.limit = new ActionLimit("ADMIN_ACTIONS", "PEOPLE_ADMIN", "PEOPLE_ADMIN_NOTED", AuditAction.ADMIN_LIMIT_REACHED, most, Duration.ofHours(1));
    }

    /** Counts one action in the transaction of the action, under the society lock. Before the number or address of the request is looked at, so the refusal tells nothing about it. */
    public void take(CurrentUser admin) {
        limiter.take(admin.societyId(), admin.memberId(), limit);
    }

    /** The action that was counted by {@link #take} is refused, which undoes the count: it is counted and recorded again after the roll-back. The caller throws. */
    public void refused(CurrentUser admin, Kind kind, HspException refusal) {
        if (COUNTED.contains(refusal.code())) {
            refusedAsAnAction(admin, kind, refusal);
        }
    }

    /** As {@link #refused} for a refusal that says nothing about other people but must cost an action too: each one writes records (B-121, no place for a message). */
    public void refusedAsAnAction(CurrentUser admin, Kind kind, HspException refusal) {
        refusal.recordAfterRollback(() -> limiter.countRefused(admin.societyId(), admin.memberId(), limit, AuditAction.ADMIN_ACTION_REFUSED,
                Map.of("kind", kind.name())));
    }

    /**
     * Runs a request of the flat screens. What {@link #takeOnFlat} counted and a roll-back took away is counted again here, before the answer, whatever ended the
     * request (a refusal, a mistake, a failure of the program). When it cannot be written, the log says so and the answer stays the same. Call it outside every
     * transaction: inside one the connection would not be back at its end.
     */
    public <T> T countingWhatWasLookedAt(Supplier<T> request) {
        if (undone.get() != null) {
            return request.get(); // the one outside counts
        }
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("The people looked at are counted after the transaction; call it outside one");
        }
        List<LookedAt> ended = new ArrayList<>();
        undone.set(ended);
        try {
            return request.get();
        } finally {
            undone.remove();
            ended.forEach(LookedAt::countAgain);
        }
    }

    /**
     * As {@link #take}, for one new person of a request that can name several (the flat screens): when the transaction is rolled back, for whatever reason, the action
     * is counted again after it. Refused at the limit it counts nothing, because the number is not looked at then. Only inside {@link #countingWhatWasLookedAt}:
     * elsewhere it refuses before any number is looked at, so no count can be lost.
     */
    public void takeOnFlat(CurrentUser admin) {
        if (undone.get() == null) {
            throw new IllegalStateException("A request that invites people on a flat runs inside countingWhatWasLookedAt");
        }
        take(admin);
        onFlat(admin).looked++;
    }

    /** The person of the last {@link #takeOnFlat} is refused: his action is counted already, what is missing is the record. The caller throws. */
    public void refusedOnFlat(CurrentUser admin, Kind kind, HspException refusal) {
        if (COUNTED.contains(refusal.code())) {
            onFlat(admin).refused = kind;
        }
    }

    /** What the transaction of this thread has looked at so far, for this admin. */
    private LookedAt onFlat(CurrentUser admin) {
        for (TransactionSynchronization known : TransactionSynchronizationManager.getSynchronizations()) {
            if (known instanceof LookedAt looked && looked.admin.memberId().equals(admin.memberId())) {
                return looked;
            }
        }
        LookedAt looked = new LookedAt(admin);
        TransactionSynchronizationManager.registerSynchronization(looked);
        return looked;
    }

    /** Counts after a roll-back what the roll-back took away, together with the one record of a refusal because of stored data. */
    private final class LookedAt implements TransactionSynchronization {

        private final CurrentUser admin;
        private int looked;
        private Kind refused;

        private LookedAt(CurrentUser admin) {
            this.admin = admin;
        }

        /** The connection is still held here, so nothing may be asked of the database: that is left to {@link #countingWhatWasLookedAt}. */
        @Override
        public void afterCompletion(int status) {
            if (status != STATUS_COMMITTED && looked > 0) {
                undone.get().add(this);
            }
        }

        private void countAgain() {
            try {
                transactions.executeWithoutResult(s -> {
                    int left = looked;
                    if (refused != null) {
                        limiter.countRefused(admin.societyId(), admin.memberId(), limit, AuditAction.ADMIN_ACTION_REFUSED, Map.of("kind", refused.name()));
                        left--; // this one is counted with its record
                    }
                    for (int i = 0; i < left; i++) {
                        limiter.count(admin.societyId(), admin.memberId(), limit);
                    }
                });
            } catch (RuntimeException e) {
                log.error("{} actions of a Society Admin could not be counted after a roll-back ({})", looked, e.getClass().getSimpleName());
            }
        }
    }
}
