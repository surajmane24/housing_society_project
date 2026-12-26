package com.hsp.billing.dto;

import java.math.BigDecimal;

/** The summary above the dues list: how many flats the filter finds, and their sums (F-005 AC-9.3). */
public record DuesTotals(long flats, BigDecimal totalDues, BigDecimal totalOverdue, BigDecimal totalAdvance) {

    /** No amount in a log. */
    @Override
    public String toString() {
        return "DuesTotals";
    }
}
