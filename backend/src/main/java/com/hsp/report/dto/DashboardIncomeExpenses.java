package com.hsp.report.dto;

import com.hsp.expense.dto.ExpenseSummary.CategoryRow;
import com.hsp.expense.dto.ExpenseSummary.CountAndAmount;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

/**
 * The dashboard part "Income and expenses" of a month (F-012 E2, F7 to F10).
 *
 * @param waiting            the expenses that wait for approval; not in {@code spent}
 * @param byCategory         one row for each category with counted expenses; together they are {@code spent}
 * @param received           null for a person who may not see payments
 * @param receivedMinusSpent may be negative; null without {@code received}
 */
public record DashboardIncomeExpenses(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) YearMonth month,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) CountAndAmount spent,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) CountAndAmount waiting,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<CategoryRow> byCategory,
        @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED) BigDecimal received,
        @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED) BigDecimal receivedMinusSpent) {

    /** No amount in a log (F-012 AC-11.11). */
    @Override
    public String toString() {
        return "DashboardIncomeExpenses";
    }
}
