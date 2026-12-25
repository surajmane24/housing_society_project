package com.hsp.complaint.dto;

import com.hsp.complaint.entity.ComplaintAbout;
import com.hsp.complaint.entity.ComplaintCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/**
 * A new complaint (AC-2.2, design 3.2). Category and "about" arrive as text, so that a wrong one is reported together with the other fields; the rules are in
 * {@code ComplaintRules}. Photos come with slice 3.
 *
 * @param flatId one of the caller's current flats; only with {@code FLAT}
 * @param place  where in the common area; only with {@code COMMON_AREA}
 */
public record ComplaintForm(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, implementation = ComplaintCategory.class) String category,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, implementation = ComplaintAbout.class) String about,
        UUID flatId,
        @Schema(maxLength = 80) String place,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = 3, maxLength = 120) String title,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = 10, maxLength = 2000) String description) {

    /** No text, name or place: this may end up in a log (design 5.6). */
    @Override
    public String toString() {
        return "ComplaintForm";
    }
}
