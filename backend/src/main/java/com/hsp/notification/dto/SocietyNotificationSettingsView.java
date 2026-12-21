package com.hsp.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * N13 and the answer of N14 (design 3.2): the five settings, the {@code version} (null while the society never saved: send null again
 * with the first save) and which Channels this server has set up (AC-11.4).
 */
public record SocietyNotificationSettingsView(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean autoDuesReminders,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int dueSoonDays,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int overdueRepeatDays,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean tenantsIncluded,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean residentBillPayment,
        @Schema(nullable = true) Long version,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) NotificationChannelStatus channels) {

    /** {@code SET_UP} when this server can send on the Channel. */
    public enum SetupState {
        SET_UP, NOT_SET_UP
    }

    public record NotificationChannelStatus(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) SetupState email,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) SetupState push) {}
}
