package com.hsp.complaint.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/** A person by name (AC-6.6: never a mobile number or an e-mail address). */
public record HandlerPerson(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID memberId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name) {

    /** No text, name or place: this may end up in a log (design 5.6). */
    @Override
    public String toString() {
        return "HandlerPerson[" + memberId + "]";
    }
}
