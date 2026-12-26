package com.hsp.complaint.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** A step of a handler that needs nothing else ("Start work"). {@code stateVersion}: the one of the handler view, in every step of a handler (design 0.7). */
public record ComplaintStepForm(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long stateVersion) {

    /** No text, name or place: this may end up in a log (design 5.6). */
    @Override
    public String toString() {
        return "ComplaintStepForm";
    }
}
