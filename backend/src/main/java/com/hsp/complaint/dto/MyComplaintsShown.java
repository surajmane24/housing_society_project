package com.hsp.complaint.dto;

import com.hsp.complaint.entity.ComplaintStatus;
import java.util.EnumSet;
import java.util.Set;

/** The filter of "My complaints" (AC-4.2). */
public enum MyComplaintsShown {
    NOT_CLOSED(EnumSet.complementOf(EnumSet.of(ComplaintStatus.CLOSED))),
    CLOSED(EnumSet.of(ComplaintStatus.CLOSED)),
    ALL(EnumSet.allOf(ComplaintStatus.class));

    private final Set<ComplaintStatus> statuses;

    MyComplaintsShown(Set<ComplaintStatus> statuses) {
        this.statuses = statuses;
    }

    public Set<ComplaintStatus> statuses() {
        return statuses;
    }
}
