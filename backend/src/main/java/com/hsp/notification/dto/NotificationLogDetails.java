package com.hsp.notification.dto;

import com.hsp.notification.api.Channel;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.api.DeliveryStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * N16 (AC-13.4): one log row with the texts as sent (inbox title and body; per Delivery the push title and body or the e-mail subject
 * and text), the masked e-mail address ({@code a***@gmail.com}) and the attempts. A secret code is shown as dots; no registration
 * token and no full address is ever part of it.
 */
public record NotificationLogDetails(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String type,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String category,
        @Schema(nullable = true) UUID flatId,
        @Schema(nullable = true) String flatLabel,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String recipientName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String title,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String body,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<NotificationLogDeliveryDetails> deliveries) {

    public record NotificationLogDeliveryDetails(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) Channel channel,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) DeliveryStatus status, @Schema(nullable = true) DeliveryReason reason,
            @Schema(nullable = true) String title, @Schema(nullable = true) String body, @Schema(nullable = true) String addressMasked,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<NotificationLogAttempt> attempts) {}

    /** {@code result} is null while the attempt is still running. */
    public record NotificationLogAttempt(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant at, @Schema(nullable = true) String result,
            @Schema(nullable = true) DeliveryReason reason) {}
}
