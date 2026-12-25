package com.hsp.complaint.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** "Withdraw" (AC-9.4); the reason may be left out. */
public record MyComplaintWithdrawForm(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0") Long statusVersion,
        @Schema(maxLength = 200) String reason) {

    /** No text, name or place: this may end up in a log (design 5.6). */
    @Override
    public String toString() {
        return "MyComplaintWithdrawForm";
    }
}
