package com.hsp.billing.dto;

import java.math.BigDecimal;

/** Of the live payments a filter finds (reversed ones left out): how many, and their sum. */
public record PaymentTotals(long liveCount, BigDecimal liveTotal) {

    /** No amount in a log. */
    @Override
    public String toString() {
        return "PaymentTotals";
    }
}
