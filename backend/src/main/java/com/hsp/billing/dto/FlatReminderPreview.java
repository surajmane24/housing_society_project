package com.hsp.billing.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * F-010 E1, S-40 (AC-14.2, AC-14.6, AC-14.7): the committee's figures of the flat, the English text with them, who will get the reminder
 * (each with his own figures, note on screen) and on which Channels, the last reminder, and whether it can be sent now.
 */
public record FlatReminderPreview(UUID flatId, String flatLabel, BigDecimal totalDues, BigDecimal overdueAmount,
        @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED) LocalDate oldestDueDate, String textEn, List<ReminderRecipient> recipients,
        @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED) FlatAccount.LastReminder lastReminder, boolean canSend,
        @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED, allowableValues = {"NO_DUES", "NOBODY", "REMINDED_RECENTLY"}) String blockedReason,
        @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED) Instant nextAllowedAt) {

    /** One person: name, OWNER or TENANT, the inbox always, push and e-mail with the reason when not sent. */
    public record ReminderRecipient(String name, @Schema(allowableValues = {"OWNER", "TENANT"}) String relation, boolean inApp, ChannelWill push, ChannelWill email) {}

    /** {@code reason} only when {@code willSend} is false ({@code NO_DEVICE}, {@code OFF_BY_YOU}, {@code NO_CONFIRMED_EMAIL}, {@code NOT_SET_UP}). */
    public record ChannelWill(boolean willSend, @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED) String reason) {}
}
