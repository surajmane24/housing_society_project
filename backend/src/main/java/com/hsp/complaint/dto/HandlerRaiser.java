package com.hsp.complaint.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

/** The raiser, for handlers (AC-6.6). */
public record HandlerRaiser(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID memberId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<HandlerRaiserFlat> flats,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Mark mark) {

    /** AC-5.6: he no longer lives in the flat of the complaint, or in the society at all. */
    public enum Mark {
        NONE,
        LEFT_FLAT,
        LEFT_SOCIETY
    }

    /** No text, name or place: this may end up in a log (design 5.6). */
    @Override
    public String toString() {
        return "HandlerRaiser[" + memberId + "]";
    }
}
