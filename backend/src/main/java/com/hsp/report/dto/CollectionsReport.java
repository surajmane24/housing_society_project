package com.hsp.report.dto;

import com.hsp.billing.dto.DuesOverview;
import com.hsp.expense.dto.ExpenseSummary.CategoryRow;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;

/**
 * The report "Collections and expenses" of a financial year (F-012 E4). Every cell is the figure of the dashboard for that month. {@code billed} is null for a person
 * who may not see bills; {@code spent}, {@code receivedMinusSpent}, {@code spentByCategory} and {@code spentTotal} for one who may not see expenses.
 *
 * @param months from April to March, or to the current month
 * @param total  the sum of the rows above it
 * @param dues   of the moment {@code madeAt}, not of the year
 */
public record CollectionsReport(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-27") String financialYear,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant madeAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<MonthRow> months,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Amounts total,
        @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED) List<CategoryRow> spentByCategory,
        @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED) BigDecimal spentTotal,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) DuesOverview dues) {

    @Schema(name = "CollectionsReportMonth")
    public record MonthRow(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) YearMonth month,
            @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED) BigDecimal billed,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal received,
            @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED) BigDecimal spent,
            @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED) BigDecimal receivedMinusSpent) {

        /** No amount in a log (AC-11.11). */
        @Override
        public String toString() {
            return "MonthRow[" + month + "]";
        }
    }

    @Schema(name = "CollectionsReportTotal")
    public record Amounts(
            @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED) BigDecimal billed,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal received,
            @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED) BigDecimal spent,
            @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED) BigDecimal receivedMinusSpent) {

        /** No amount in a log (AC-11.11). */
        @Override
        public String toString() {
            return "Amounts";
        }
    }

    /** No amount in a log (F-012 AC-11.11). */
    @Override
    public String toString() {
        return "CollectionsReport";
    }
}
