package com.hsp.notice.dto;

import com.hsp.notice.entity.NoticeCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * One notice (AC-9.1). Title and text are plain text: the apps show them as text nodes, never as HTML.
 *
 * @param publishedAt absent for a draft
 * @param updatedAt   the last change of title, text or files after publishing (AC-6.2)
 * @param manage      only for a person with {@code NOTICES_MANAGE}; everybody else gets no status, last day, name, reason or count
 */
public record NoticeDetails(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String title,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) NoticeCategory category,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String text,
        Instant publishedAt,
        Instant updatedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean urgent,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean pinned,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<NoticeFileView> files,
        NoticeManageView manage) {

    /** No title or text: this may end up in a log (design 5.4). */
    @Override
    public String toString() {
        return "NoticeDetails[" + id + "]";
    }
}
