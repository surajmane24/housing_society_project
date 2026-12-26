package com.hsp.complaint.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** "Work given to" (AC-7.3): a name of a worker; empty takes it away. */
public record ComplaintWorkForm(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long stateVersion,
        @Schema(maxLength = 80) String text) {

    /** No text, name or place: this may end up in a log (design 5.6). */
    @Override
    public String toString() {
        return "ComplaintWorkForm";
    }
}
