package com.hsp.notice.dto;

import com.hsp.notice.entity.NoticeState;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;

/** The part of a notice that only a person with {@code NOTICES_MANAGE} gets: status, last day, version, names, reason (AC-7.3, AC-9.3). */
public record NoticeManageView(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long version,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) NoticeState state,
        LocalDate showUntil,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) NoticePersonRef createdBy,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt,
        NoticePersonRef publishedBy,
        NoticePersonRef changedBy,
        Instant changedAt,
        NoticePersonRef withdrawnBy,
        Instant withdrawnAt,
        String withdrawReason,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) NoticeActions actions) {

    /** No reason or name: this may end up in a log (design 5.4). */
    @Override
    public String toString() {
        return "NoticeManageView[version " + version + ", " + state + "]";
    }
}
