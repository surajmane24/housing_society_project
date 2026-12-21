package com.hsp.notification.dto;

import com.hsp.notification.api.Channel;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.api.DeliveryStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * N15 (AC-13.1): one Notification of the log: who got it, for which flat, and per Channel what became of it. The inbox is always
 * {@code SENT} (the item was made), or {@code SKIPPED NO_INBOX} for a type without an inbox. No text, address or token here.
 */
public record NotificationLogItem(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String type,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String category,
        @Schema(nullable = true) UUID flatId,
        @Schema(nullable = true) String flatLabel,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String recipientName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<NotificationLogDelivery> deliveries) {

    public record NotificationLogDelivery(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) Channel channel,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) DeliveryStatus status, @Schema(nullable = true) DeliveryReason reason) {}
}
