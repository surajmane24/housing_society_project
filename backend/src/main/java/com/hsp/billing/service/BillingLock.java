package com.hsp.billing.service;

import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.limit.PersonPlaces.Place;
import com.hsp.common.limit.SocietyWaits;
import com.hsp.common.tenancy.SocietyContext;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * The billing lock of a society (ADR-013, D-2): the first statement of every billing write (settings, heads, rates, selected
 * flats, generate, cancel). It lasts until the end of the transaction. Busy = 409 {@code BILLING_BUSY}. A reversal takes the lock of the bank
 * statement lines before it, and nobody asks for that one while he holds this one (remark of 2027-01-02).
 */
@Component
public class BillingLock {

    private static final long WAIT_NANOS = 3_000_000_000L;
    private static final long RETRY_MILLIS = 100;

    private final AdvisoryLock locks;
    private final SocietyWaits waits;

    public BillingLock(AdvisoryLock locks, SocietyWaits waits) {
        this.locks = locks;
        this.waits = waits;
    }

    static String key() {
        return "billing:" + SocietyContext.require();
    }

    /** For a manual bill run only: takes the lock or answers {@code BILLING_BUSY} at once, because a run never queues behind another one. Needs a running transaction (trap 5). */
    public void acquire() {
        if (!tryAcquire()) {
            throw new HspException(ErrorCode.BILLING_BUSY, "Billing lock of the society is held");
        }
    }

    /**
     * For every other billing write: payments, reversals, waivers, charges and opening balances (F-005 D-2, trap 12), and since F-012.1 (ADR-013, remark of 2027-01-01)
     * also cancellations, the settings and the charge heads, so that a record run that takes the lock line by line lets them in. Tries every 100 ms for at most 3 seconds,
     * then answers {@code BILLING_BUSY}. It never uses the blocking {@code pg_advisory_xact_lock}: a waiting request would hold a connection
     * and could not be given up. B-120: only a few requests of a society wait, the next one gets the answer at once.
     */
    public void acquireWaiting() {
        if (tryAcquire()) {
            return;
        }
        try (Place place = waits.place(SocietyContext.require())
                .orElseThrow(() -> new HspException(ErrorCode.BILLING_BUSY, "Too many requests wait for the billing lock of the society"))) {
            keepTrying();
        }
    }

    private void keepTrying() {
        long until = System.nanoTime() + WAIT_NANOS;
        while (!tryAcquire()) {
            if (System.nanoTime() >= until) {
                throw new HspException(ErrorCode.BILLING_BUSY, "Billing lock of the society is held");
            }
            try {
                Thread.sleep(RETRY_MILLIS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new HspException(ErrorCode.BILLING_BUSY, "Interrupted while waiting for the billing lock");
            }
        }
    }

    /** For the automatic run: false when somebody else holds the lock. */
    public boolean tryAcquire() {
        if (TransactionSynchronizationManager.hasResource(BillingLock.class)) {
            return true; // this transaction already holds it
        }
        if (!locks.tryLock(key())) {
            return false;
        }
        TransactionSynchronizationManager.bindResource(BillingLock.class, Boolean.TRUE);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                TransactionSynchronizationManager.unbindResourceIfPossible(BillingLock.class);
            }
        });
        return true;
    }

    /** {@code ChargeService.issue} calls this first: numbers may only be made while the lock is held. */
    public void requireHeld() {
        if (!TransactionSynchronizationManager.hasResource(BillingLock.class)) {
            throw new IllegalStateException("The billing lock must be held before bills are issued");
        }
    }
}
