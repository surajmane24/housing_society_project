package com.hsp.statement.service;

import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.limit.SocietyWaits;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Transactions that change more than one line: the matching, the twins of a changed line, a reversed payment. They go one after the other in a society, so two of them never
 * wait for each other's rows. Whoever needs the billing lock too, and that is only a reversal, takes this one first: nobody asks for it while he holds the billing lock (A-11).
 */
@Component
class LineChanges {

    private static final int TRIES = 3;

    private final TransactionTemplate tx;
    private final AdvisoryLock locks;
    private final SocietyWaits waits;

    LineChanges(TransactionTemplate tx, AdvisoryLock locks, SocietyWaits waits) {
        this.waits = waits;
        this.tx = tx;
        this.locks = locks;
    }

    /** In the running transaction. Only a few requests of a society wait for it (B-120). */
    void lock(UUID societyId) {
        String key = key(societyId);
        waits.lock(societyId, () -> locks.tryLock(key), () -> locks.lock(key));
    }

    /** The second guard of a reversal, which took the lock when it began: then this costs nothing. Code that began without it waits here, without a place and never refused. */
    void lockUnderTheBillingLock(UUID societyId) {
        locks.lock(key(societyId));
    }

    private static String key(UUID societyId) {
        return "statement-lines:" + societyId;
    }

    /**
     * One transaction. A person or a record run that changed one of the lines at the same moment goes first; then everything is read and done again. The work must call
     * {@link #lock} itself. A stale version that came from a screen stays stale and is refused the last time.
     */
    <T> T run(Supplier<T> work) {
        for (int i = 1;; i++) {
            try {
                return tx.execute(status -> work.get());
            } catch (OptimisticLockingFailureException e) {
                if (i == TRIES) {
                    throw e;
                }
            }
        }
    }
}
