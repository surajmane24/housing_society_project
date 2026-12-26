package com.hsp.complaint.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/** The rating of the raiser (US-12). */
public record ResidentRating(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int stars,
        String text,
        Instant textRemovedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant ratedAt) {

    /** No text, name or place: this may end up in a log (design 5.6). */
    @Override
    public String toString() {
        return "ResidentRating";
    }
}
