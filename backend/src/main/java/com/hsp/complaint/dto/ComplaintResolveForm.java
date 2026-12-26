package com.hsp.complaint.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** What was done; the raiser reads it (AC-8.2). */
public record ComplaintResolveForm(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long stateVersion,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = 5, maxLength = 1000) String note) {

    /** No text, name or place: this may end up in a log (design 5.6). */
    @Override
    public String toString() {
        return "ComplaintResolveForm";
    }
}
