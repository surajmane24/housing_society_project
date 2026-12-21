package com.hsp.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** N15: newest first, fixed order (design 3.4). */
public record NotificationLogPage(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<NotificationLogItem> items,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int page,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int size,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long totalItems) {}
