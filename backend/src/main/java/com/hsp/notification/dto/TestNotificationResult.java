package com.hsp.notification.dto;

import com.hsp.notification.api.Channel;
import com.hsp.notification.api.DeliveryReason;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

/**
 * N10 (AC-12.2): per Channel (inbox, push, e-mail) whether the test message was sent, with the reason when it was not
 * ("No confirmed e-mail", "No phone registered", "Not set up on this server"). {@code SENDING}: no result yet, ask again with the id (B-046).
 */
public record TestNotificationResult(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<TestChannelResult> results) {

    public enum TestStatus {
        SENDING, SENT, NOT_SENT
    }

    public record TestChannelResult(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) Channel channel,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) TestStatus status, @Schema(nullable = true) DeliveryReason reason) {}
}
