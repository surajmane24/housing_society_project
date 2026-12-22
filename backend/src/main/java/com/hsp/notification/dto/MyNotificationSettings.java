package com.hsp.notification.dto;

import com.hsp.notification.dto.SocietyNotificationSettingsView.NotificationChannelStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * N6 and the answer of N7 (design 3.2): only the Categories shown to the caller's roles (AC-9.6); the inbox is always on (AC-9.1);
 * {@code locked} switches cannot be changed (AC-9.3, reason text {@code notificationSettings.lockedReason}); the person's own e-mail
 * address and whether it is confirmed; which Channels this server has set up; the number of registered phones (a count only).
 */
public record MyNotificationSettings(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<MyCategorySettings> categories,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) MyEmailState email,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) NotificationChannelStatus channels,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int devices) {

    /** One Category: the inbox is {@code ALWAYS}; push and e-mail are switches. */
    public record MyCategorySettings(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) String category,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String inApp,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PreferenceSwitch push,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PreferenceSwitch email) {}

    public record PreferenceSwitch(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean enabled,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean locked) {}

    /** {@code address} is the caller's own, null when none; the e-mail address is confirmed with the code (US-6). */
    public record MyEmailState(@Schema(nullable = true) String address, @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean confirmed) {}
}
