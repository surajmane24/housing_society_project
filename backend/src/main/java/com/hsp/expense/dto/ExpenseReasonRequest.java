package com.hsp.expense.dto;

import com.hsp.common.text.ReasonRules;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/**
 * Cancel (AC-4.5) or reject (AC-6.3) the expense in the version the person saw. The reason has 5 to 200 characters, checked in
 * {@code ReasonRules.require} (B-055).
 */
public record ExpenseReasonRequest(
        @NotNull(message = "{validation.required}") Long version,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = ReasonRules.MIN, maxLength = ReasonRules.MAX) String reason) {

    /** Not the reason: this may end up in a log (design 7.3). */
    @Override
    public String toString() {
        return "ExpenseReasonRequest[version " + version + "]";
    }
}
