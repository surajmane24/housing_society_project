package com.hsp.expense.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** What the caller may do with an expense at this moment, for the buttons of the details page. */
public record ExpenseActions(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean change,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean cancel) {}
