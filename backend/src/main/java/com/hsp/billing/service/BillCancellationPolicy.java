package com.hsp.billing.service;

import com.hsp.billing.entity.Bill;
import java.util.List;

/**
 * Extension point (ADR-013): every bean is asked before bills are cancelled (one bill, or all live bills of a month in ONE call) and
 * may refuse by throwing {@code HspException(BILL_HAS_PAYMENT)}. F-005 adds {@link BillPaymentPolicy}: "has a payment".
 */
public interface BillCancellationPolicy {

    void check(List<Bill> bills);
}
