package com.hsp.complaint.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/** The rating of the raiser (AC-12.1). {@code stars} is read as a decimal so that 4.5 is refused and not cut to 4. */
public record ComplaintRatingForm(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, implementation = Integer.class, minimum = "1", maximum = "5") BigDecimal stars,
        @Schema(maxLength = 500) String text) {

    /** No text, name or place: this may end up in a log (design 5.6). */
    @Override
    public String toString() {
        return "ComplaintRatingForm";
    }
}
