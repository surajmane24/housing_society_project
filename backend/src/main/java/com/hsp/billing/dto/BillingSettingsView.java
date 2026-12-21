package com.hsp.billing.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.YearMonth;

/** Billing settings of the society; defaults when never saved (AC-4.1). Months are {@code "YYYY-MM"} (D-9). Late fee is Off until set (AC-10.1). */
public record BillingSettingsView(
        boolean autoBilling,
        @Schema(type = "string", pattern = "^[0-9]{4}-(0[1-9]|1[0-2])$", example = "2026-12", nullable = true) YearMonth firstBillingMonth,
        int billDay,
        int dueDays,
        String billNote,
        Long version,
        boolean billsExist,
        @Schema(type = "string", pattern = "^[0-9]{4}-(0[1-9]|1[0-2])$", example = "2026-12") YearMonth firstOpenMonth,
        int activeHeadCount,
        LateFeeSettings lateFee) {}
