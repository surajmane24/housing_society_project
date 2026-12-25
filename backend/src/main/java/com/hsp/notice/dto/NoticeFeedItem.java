package com.hsp.notice.dto;

import com.hsp.notice.entity.NoticeCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

/**
 * One notice of the feed (AC-8.1). {@code type} is there for F-009, which adds other kinds to the same feed.
 *
 * @param textStart the first 200 characters of the text, each line break as a space
 * @param isNew     the person has not opened it yet
 */
public record NoticeFeedItem(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Type type,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String title,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) NoticeCategory category,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant publishedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String textStart,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean urgent,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean pinned,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean isNew,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "How many pictures") int pictures,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "How many PDFs") int pdfs) {

    public enum Type {
        NOTICE
    }

    /** No title or text: this may end up in a log (design 5.4). */
    @Override
    public String toString() {
        return "NoticeFeedItem[" + id + "]";
    }
}
