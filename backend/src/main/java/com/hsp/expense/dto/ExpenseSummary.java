package com.hsp.expense.dto;

import com.hsp.expense.entity.ExpenseCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

/**
 * The spending of one month and of its financial year (US-7), always worked out from the expenses themselves (AC-7.8).
 *
 * @param rows    one per category that has counted expenses, in the order of the categories
 * @param waiting the expenses of the month that wait for approval; not in any other figure
 */
public record ExpenseSummary(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) YearMonth month,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<CategoryRow> rows,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) CountAndAmount total,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) CountAndAmount waiting,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Year financialYear) {

    @Schema(name = "ExpenseSummaryRow")
    public record CategoryRow(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ExpenseCategory category,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long count,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal amount) {

        /** No amount in a log. */
        @Override
        public String toString() {
            return "CategoryRow";
        }
    }

    @Schema(name = "ExpenseCountAndAmount")
    public record CountAndAmount(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long count,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal amount) {

        /** No amount in a log. */
        @Override
        public String toString() {
            return "CountAndAmount";
        }
    }

    /** All twelve months from April to March; a month without expenses has 0.00. */
    @Schema(name = "ExpenseYear")
    public record Year(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-27") String label,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<MonthAmount> months,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal total) {}

    @Schema(name = "ExpenseMonth")
    public record MonthAmount(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) YearMonth month,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal amount) {}
}
