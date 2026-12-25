package com.hsp.complaint.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * A comment of the raiser (AC-10.1). Photos come with slice 3.
 *
 * @param kind may be left out; anything else than {@code COMMENT} is refused, so that a note of the committee can never come from here (AC-10.10)
 */
public record MyComplaintCommentForm(
        @Schema(allowableValues = "COMMENT") String kind,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = 1, maxLength = 1000) String text) {

    /** No text, name or place: this may end up in a log (design 5.6). */
    @Override
    public String toString() {
        return "MyComplaintCommentForm";
    }
}
