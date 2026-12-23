package com.hsp.expense.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** Cancel an expense (AC-4.5). The reason has 5 to 200 characters after trimming, checked in {@code ExpenseRules.requireReason} (B-055). */
public record ExpenseCancelRequest(
        @NotNull(message = "{validation.required}") Long version,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = 5, maxLength = 200) String reason) {}
