package com.hsp.complaint.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/**
 * A text or a photo is taken away (AC-11.1, AC-11.2).
 *
 * @param targetId the entry of the text for {@code ENTRY_TEXT}, the photo for {@code PHOTO}; not for the others
 * @param reason   for handlers only; may be left out for an own photo of a complaint that is not closed (AC-11.3)
 */
public record ComplaintRemovalForm(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, allowableValues = {"TITLE", "DESCRIPTION", "PLACE", "ENTRY_TEXT", "RATING_TEXT", "PHOTO"}) String target,
        UUID targetId,
        @Schema(minLength = 5, maxLength = 200) String reason) {

    /** No text, name or place: this may end up in a log (design 5.6). */
    @Override
    public String toString() {
        return "ComplaintRemovalForm";
    }
}
