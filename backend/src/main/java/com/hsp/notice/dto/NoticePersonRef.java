package com.hsp.notice.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/** A person of the committee in the manager part of a notice. Residents never get one (AC-9.3). */
public record NoticePersonRef(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID memberId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name) {

    @Override
    public String toString() {
        return "NoticePersonRef[" + memberId + "]";
    }
}
