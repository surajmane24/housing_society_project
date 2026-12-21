package com.hsp.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

/** N3, N4: one Inbox item with its full text; {@code source} only when the item has one (AC-4.6: "Open" only when available). */
public record InboxItemDetails(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String type,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String category,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String title,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String bodyStart,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean read,
        String flatLabel,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String body,
        Instant readAt,
        InboxItemSource source) {

    /** What the item is about; {@code available} false = show no "Open" and no data of the Source. */
    public record InboxItemSource(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String kind,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean available) {}
}
