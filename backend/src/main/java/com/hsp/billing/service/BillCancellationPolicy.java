package com.hsp.billing.service;

import com.hsp.billing.entity.Bill;

/**
 * Extension point (ADR-013): every bean is asked before a bill is cancelled and may refuse by throwing
 * {@code HspException(BILL_HAS_PAYMENT)}. F-004 has none; F-005 adds "has a payment".
 */
public interface BillCancellationPolicy {

    void check(Bill bill);
}
