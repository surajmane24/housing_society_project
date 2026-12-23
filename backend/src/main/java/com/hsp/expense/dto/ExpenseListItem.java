package com.hsp.expense.dto;

import com.hsp.expense.entity.ExpenseCategory;
import com.hsp.expense.entity.ExpenseStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** One line of the expenses list (AC-3.1). */
public record ExpenseListItem(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LocalDate expenseDate,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ExpenseCategory category,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String vendor,
        String description,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal amount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ExpenseStatus status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int fileCount) {

    /** No vendor, amount or text: this may end up in a log (design 7.3). */
    @Override
    public String toString() {
        return "ExpenseListItem[" + id + "]";
    }
}
