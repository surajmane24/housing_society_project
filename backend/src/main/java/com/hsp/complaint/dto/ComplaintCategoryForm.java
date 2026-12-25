package com.hsp.complaint.dto;

import com.hsp.complaint.entity.ComplaintCategory;
import io.swagger.v3.oas.annotations.media.Schema;

/** The right category (AC-8.5); as text, so that a wrong one is a field error. */
public record ComplaintCategoryForm(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long stateVersion,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, implementation = ComplaintCategory.class) String category) {

    /** No text, name or place: this may end up in a log (design 5.6). */
    @Override
    public String toString() {
        return "ComplaintCategoryForm";
    }
}
