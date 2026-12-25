package com.hsp.complaint.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * What a handler writes under a complaint. Photos come with slice 3.
 *
 * @param kind {@code NOTE} for the committee only, {@code REPLY} for the resident; left out it is a note, so a text sent without a choice never reaches the resident
 *             (AC-10.4)
 */
public record ComplaintEntryForm(
        @Schema(allowableValues = {"NOTE", "REPLY"}, defaultValue = "NOTE") String kind,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = 1, maxLength = 1000) String text) {

    /** No text, name or place: this may end up in a log (design 5.6). */
    @Override
    public String toString() {
        return "ComplaintEntryForm";
    }
}
