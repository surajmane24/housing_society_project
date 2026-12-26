package com.hsp.complaint.dto;

import com.hsp.common.validation.NoNullElements;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/**
 * A comment of the raiser (AC-10.1).
 *
 * @param kind may be left out; anything else than {@code COMMENT} is refused, so that a note of the committee can never come from here (AC-10.10)
 * @param photoIds the caller's uploaded photos; may be left out
 */
public record MyComplaintCommentForm(
        @Schema(allowableValues = "COMMENT") String kind,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = 1, maxLength = 1000) String text,
        @Size(max = ComplaintEntryForm.MAX_PHOTOS, message = "{validation.size}") @NoNullElements List<UUID> photoIds) {

    /** No text, name or place: this may end up in a log (design 5.6). */
    @Override
    public String toString() {
        return "MyComplaintCommentForm";
    }
}
