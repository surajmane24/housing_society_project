package com.hsp.complaint.dto;

import com.hsp.common.validation.NoNullElements;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/**
 * What a handler writes under a complaint.
 *
 * @param kind {@code NOTE} for the committee only, {@code REPLY} for the resident; left out it is a note, so a text sent without a choice never reaches the resident
 *             (AC-10.4)
 * @param photoIds the caller's uploaded photos; may be left out
 */
public record ComplaintEntryForm(
        @Schema(allowableValues = {"NOTE", "REPLY"}, defaultValue = "NOTE") String kind,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = 1, maxLength = 1000) String text,
        @Size(max = ComplaintEntryForm.MAX_PHOTOS, message = "{validation.size}") @NoNullElements List<UUID> photoIds) {

    /** Of a comment or a note (AC-10.2). */
    public static final int MAX_PHOTOS = 2;

    /** No text, name or place: this may end up in a log (design 5.6). */
    @Override
    public String toString() {
        return "ComplaintEntryForm";
    }
}
