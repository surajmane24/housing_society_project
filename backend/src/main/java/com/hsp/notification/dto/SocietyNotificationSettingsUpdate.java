package com.hsp.notification.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** N14 (AC-11.1): ranges as in V18; {@code version} is null only for the very first save. */
public record SocietyNotificationSettingsUpdate(
        @NotNull(message = "{validation.required}") Boolean autoDuesReminders,
        @NotNull(message = "{validation.required}") @Min(value = 1, message = "{validation.min}") @Max(value = 15, message = "{validation.max}") Integer dueSoonDays,
        @NotNull(message = "{validation.required}") @Min(value = 3, message = "{validation.min}") @Max(value = 30, message = "{validation.max}") Integer overdueRepeatDays,
        @NotNull(message = "{validation.required}") Boolean tenantsIncluded,
        @NotNull(message = "{validation.required}") Boolean residentBillPayment,
        Long version) {}
