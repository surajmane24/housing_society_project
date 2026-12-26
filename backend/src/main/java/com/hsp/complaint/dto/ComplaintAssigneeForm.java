package com.hsp.complaint.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/** Who looks after the complaint (AC-7.1, AC-7.2); {@code memberId} null or absent: nobody. */
public record ComplaintAssigneeForm(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long stateVersion,
        UUID memberId) {

    /** No text, name or place: this may end up in a log (design 5.6). */
    @Override
    public String toString() {
        return "ComplaintAssigneeForm";
    }
}
