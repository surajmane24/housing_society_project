package com.hsp.billing.dto;

/** Days overdue of the oldest due (AC-9.2): 1 to 30, 31 to 60, 61 to 90, over 90. */
public enum OverdueBand {
    D1_30(1, 30), D31_60(31, 60), D61_90(61, 90), OVER_90(91, Integer.MAX_VALUE);

    private final int from;
    private final int to;

    OverdueBand(int from, int to) {
        this.from = from;
        this.to = to;
    }

    public boolean contains(int days) {
        return days >= from && days <= to;
    }
}
