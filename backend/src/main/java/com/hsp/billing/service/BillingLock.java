package com.hsp.billing.service;

import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.tenancy.SocietyContext;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * The billing lock of a society (ADR-013, D-2): the first statement of every billing write (settings, heads, rates, selected
 * flats, generate, cancel). It lasts until the end of the transaction. Busy = 409 {@code BILLING_BUSY}.
 */
@Component
public class BillingLock {

    private final AdvisoryLock locks;

    public BillingLock(AdvisoryLock locks) {
        this.locks = locks;
    }

    static String key() {
        return "billing:" + SocietyContext.require();
    }

    /** Takes the lock or answers {@code BILLING_BUSY}. Needs a running transaction (trap 5). */
    public void acquire() {
        if (!tryAcquire()) {
            throw new HspException(ErrorCode.BILLING_BUSY, "Billing lock of the society is held");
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
