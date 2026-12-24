package com.hsp.notice.dto;

import com.hsp.notice.entity.NoticeCategory;
import com.hsp.notice.entity.NoticeState;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** One line of the committee's list of all notices (AC-7.1). */
public record NoticeListItem(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String title,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) NoticeCategory category,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) NoticeState state,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean urgent,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean pinned,
        Instant publishedAt,
        LocalDate showUntil,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "How many files") int files,
        @Schema(description = "Absent for a draft and for a caller who may not see read receipts") NoticeReadCount read) {

    /** No title: this may end up in a log (design 5.4). */
    @Override
    public String toString() {
        return "NoticeListItem[" + id + "]";
    }
}
