package com.hsp.expense.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;

/**
 * A page of expenses.
 *
 * @param countedTotal the sum of the counted ones among everything the filter finds, not only of the page (AC-3.2)
 * @param waitingForMe how many expenses of all months wait for a decision of the caller; no filter changes it and his own are not in it (AC-6.8)
 */
public record ExpensePage(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<ExpenseListItem> items,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int page,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int size,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long totalItems,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal countedTotal,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long waitingForMe) {}
