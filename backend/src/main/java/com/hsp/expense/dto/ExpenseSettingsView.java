package com.hsp.expense.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * "Expenses need approval by a second person" (F-007 US-5).
 *
 * @param version   the version to send with a change; absent while nobody has saved the setting
 * @param approvers how many Active people are Society Admin or Treasurer now; turning the setting On needs two (AC-5.3)
 */
public record ExpenseSettingsView(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean approvalRequired,
        Long version,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int approvers) {}
