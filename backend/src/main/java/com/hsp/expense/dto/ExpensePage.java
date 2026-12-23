package com.hsp.expense.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;

/** A page of expenses. {@code countedTotal} is the sum of the counted ones among everything the filter finds, not only of the page (AC-3.2). */
public record ExpensePage(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<ExpenseListItem> items,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int page,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int size,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long totalItems,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal countedTotal) {}
