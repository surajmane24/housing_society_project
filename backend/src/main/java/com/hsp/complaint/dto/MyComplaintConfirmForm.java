package com.hsp.complaint.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** "Yes, it is solved" (AC-9.2). {@code statusVersion}: the one of the view he has open, in every step of the raiser (design 0.7). */
public record MyComplaintConfirmForm(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0") Long statusVersion,
        ComplaintRatingForm rating) {

    /** No text, name or place: this may end up in a log (design 5.6). */
    @Override
    public String toString() {
        return "MyComplaintConfirmForm";
    }
}
