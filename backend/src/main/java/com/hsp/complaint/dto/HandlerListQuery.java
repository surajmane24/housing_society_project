package com.hsp.complaint.dto;

import com.hsp.complaint.entity.ComplaintAbout;
import com.hsp.complaint.entity.ComplaintCategory;
import com.hsp.complaint.entity.ComplaintStatus;
import java.time.LocalDate;
import java.util.List;

/** The filters of "All complaints" as they came (AC-6.2); every one may be left out, and those that are given must all fit. */
public record HandlerListQuery(List<ComplaintStatus> status, ComplaintCategory category, ComplaintAbout about, String assigned, Boolean pastTarget, LocalDate from, LocalDate to, Rating rating,
        String q) {

    public enum Rating {
        /** 1 or 2 stars. */
        LOW,
        /** 3 stars. */
        MID,
        /** 4 or 5 stars. */
        HIGH,
        /** Not rated. */
        NONE
    }

    /** What somebody typed into the search box may be a name (design 5.6). */
    @Override
    public String toString() {
        return "HandlerListQuery";
    }
}
