package com.hsp.complaint.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/**
 * A text is taken away (AC-11.2). Photos come with slice 3.
 *
 * @param targetId the entry of the text, for {@code ENTRY_TEXT} only
 * @param reason   for handlers only
 */
public record ComplaintRemovalForm(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, allowableValues = {"TITLE", "DESCRIPTION", "ENTRY_TEXT", "RATING_TEXT"}) String target,
        UUID targetId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = 5, maxLength = 200) String reason) {

    /** No text, name or place: this may end up in a log (design 5.6). */
    @Override
    public String toString() {
        return "ComplaintRemovalForm";
    }
}
