package com.hsp.billing.dto;

import java.util.UUID;

/** What the committee looks for in the dues list. {@code overdueOnly} and {@code band} belong to the view DUES; the other view ignores them. */
public record DuesFilter(DuesView view, UUID wingId, boolean overdueOnly, OverdueBand band, String search) {

    /** Every flat that owes money. */
    public static final DuesFilter ALL_DUES = new DuesFilter(DuesView.DUES, null, false, null, null);
    /** The defaulters list. */
    public static final DuesFilter OVERDUE = new DuesFilter(DuesView.DUES, null, true, null, null);
    /** Every flat that has paid ahead. */
    public static final DuesFilter ADVANCES = new DuesFilter(DuesView.ADVANCE, null, false, null, null);

    public DuesFilter {
        view = view == null ? DuesView.DUES : view;
    }

    /** The defaulters list with its filter by days. */
    public static DuesFilter overdue(OverdueBand band) {
        return new DuesFilter(DuesView.DUES, null, true, band, null);
    }

    /** What somebody typed into the search box may be a name. */
    @Override
    public String toString() {
        return "DuesFilter";
    }
}
