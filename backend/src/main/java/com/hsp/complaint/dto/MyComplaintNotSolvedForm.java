package com.hsp.complaint.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** "No, it is not solved" (AC-9.3). */
public record MyComplaintNotSolvedForm(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0") Long statusVersion,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = 5, maxLength = 500) String reason) {

    /** No text, name or place: this may end up in a log (design 5.6). */
    @Override
    public String toString() {
        return "MyComplaintNotSolvedForm";
    }
}
