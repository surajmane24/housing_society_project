package com.hsp.expense.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * What the caller may do with an expense at this moment, for the buttons of the details page.
 *
 * @param decide approve or reject it: it waits and somebody else sent it (BR-4)
 */
public record ExpenseActions(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean change,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean cancel,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean decide) {}
