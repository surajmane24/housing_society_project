package com.hsp.billing.service;

import com.hsp.billing.dto.BillFilter;
import com.hsp.billing.dto.BillTotals;
import com.hsp.billing.dto.BilledFigures;
import com.hsp.billing.dto.DuesOverview;
import com.hsp.billing.dto.PaymentFilter;
import com.hsp.billing.dto.PaymentTotals;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * What was billed, what was received and what is owed (F-012 F1 to F6), for the dashboard and the reports. It adds up nothing itself: every figure is the summary
 * of the bills, payments or dues list with the filter of the link behind the figure, made by the method the list itself calls. The caller decides who may see them.
 */
@Service
@Transactional(readOnly = true)
public class BillingFigures {

    private final BillQueryService bills;
    private final PaymentQueryService payments;
    private final DuesListService dues;

    public BillingFigures(BillQueryService bills, PaymentQueryService payments, DuesListService dues) {
        this.bills = bills;
        this.payments = payments;
        this.dues = dues;
    }

    /** By bill date, both days included (F1, F2). */
    public BilledFigures billed(LocalDate from, LocalDate to) {
        BillTotals all = bills.totals(BillFilter.live(from, to));
        return new BilledFigures(all.liveTotal(), all.monthlyTotal(), all.liveTotal().subtract(all.monthlyTotal()), all.outstandingTotal());
    }

    /** By date received, both days included (F3). */
    public PaymentTotals received(LocalDate from, LocalDate to) {
        return payments.totals(PaymentFilter.live(from, to));
    }

    /** Today (F4 to F6). */
    public DuesOverview dues() {
        return dues.overview();
    }
}
