package com.hsp.billing.dto;

import com.hsp.common.text.SafeText;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.YearMonth;

/** The settings form (design 3.2). {@code version} is null only for the very first save. A missing {@code lateFee} leaves the late-fee setting as it is. */
public record BillingSettingsUpdate(
        @NotNull(message = "{validation.required}") Boolean autoBilling,
        @Schema(type = "string", pattern = "^[0-9]{4}-(0[1-9]|1[0-2])$", example = "2026-12", nullable = true) YearMonth firstBillingMonth,
        @NotNull(message = "{validation.required}") @Min(value = 1, message = "{validation.min}") @Max(value = 28, message = "{validation.max}") Integer billDay,
        @NotNull(message = "{validation.required}") @Min(value = 0, message = "{validation.min}") @Max(value = 60, message = "{validation.max}") Integer dueDays,
        @Size(max = 500, message = "{validation.size}") @SafeText(allowLineBreaks = true) String billNote,
        Long version,
        @Valid LateFeeSettings lateFee) {

    /** The form of F-004 (no late-fee part): kept for the callers that do not know late fee. */
    public BillingSettingsUpdate(Boolean autoBilling, YearMonth firstBillingMonth, Integer billDay, Integer dueDays, String billNote, Long version) {
        this(autoBilling, firstBillingMonth, billDay, dueDays, billNote, version, null);
    }
}
