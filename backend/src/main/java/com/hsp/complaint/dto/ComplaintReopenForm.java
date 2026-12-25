package com.hsp.complaint.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Why the committee reopens it; the raiser reads it (AC-8.4). */
public record ComplaintReopenForm(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long stateVersion,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = 5, maxLength = 200) String reason) {

    /** No text, name or place: this may end up in a log (design 5.6). */
    @Override
    public String toString() {
        return "ComplaintReopenForm";
    }
}
