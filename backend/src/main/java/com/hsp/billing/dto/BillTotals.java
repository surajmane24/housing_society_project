package com.hsp.billing.dto;

import java.math.BigDecimal;

/** Of the live bills a filter finds: how many, the sum of their totals, the part of it from monthly bills (the rest is one-time charges), and what is still unpaid on them today. */
public record BillTotals(long liveCount, BigDecimal liveTotal, BigDecimal monthlyTotal, BigDecimal outstandingTotal) {

    /** No amount in a log. */
    @Override
    public String toString() {
        return "BillTotals";
    }
}
