package com.hsp.report.dto;

import com.hsp.billing.dto.BilledFigures;
import com.hsp.billing.dto.DuesOverview;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;

/**
 * The dashboard part "Bills and collections" (F-012 E1, F1 to F6).
 *
 * @param month    of {@code billed} and {@code received}
 * @param asOf     the moment of {@code dues}, which belong to no month
 * @param billed   null for a person who may not see bills
 */
public record DashboardCollections(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) YearMonth month,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant asOf,
        @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED) BilledFigures billed,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) MoneyReceived received,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) DuesOverview dues) {

    /** Live payments by date received. */
    public record MoneyReceived(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long count,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal amount) {

        /** No amount in a log (AC-11.11). */
        @Override
        public String toString() {
            return "MoneyReceived";
        }
    }

    /** No amount in a log (F-012 AC-11.11). */
    @Override
    public String toString() {
        return "DashboardCollections";
    }
}
