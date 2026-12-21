package com.hsp.billing.service;

import com.hsp.billing.repository.BillRepository;
import com.hsp.billing.repository.FlatCreditRepository;
import com.hsp.billing.repository.FlatDueRepository;
import com.hsp.billing.repository.PaymentRepository;
import com.hsp.flat.service.FlatHistoryLookup;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * F-005 AC-7.9: a flat with a bill, a payment or an opening balance (also cancelled, reversed or cleared) cannot be deleted. It first
 * takes the billing lock (waiting up to 3 seconds), so a payment cannot be recorded for the flat while it is checked and deleted
 * (trap 13: read only after the lock).
 */
@Component
public class BillingFlatHistory implements FlatHistoryLookup {

    private final BillingLock lock;
    private final BillRepository bills;
    private final PaymentRepository payments;
    private final FlatDueRepository dues;
    private final FlatCreditRepository credits;

    public BillingFlatHistory(BillingLock lock, BillRepository bills, PaymentRepository payments, FlatDueRepository dues, FlatCreditRepository credits) {
        this.lock = lock;
        this.bills = bills;
        this.payments = payments;
        this.dues = dues;
        this.credits = credits;
    }

    @Override
    public boolean hasHistory(UUID flatId) {
        lock.acquireWaiting();
        // a cleared opening balance is soft-deleted, so its voided due or credit is the trace that is left
        return bills.existsByFlatId(flatId) || payments.existsByFlatId(flatId) || dues.existsByFlatId(flatId) || credits.existsByFlatId(flatId);
    }
}
