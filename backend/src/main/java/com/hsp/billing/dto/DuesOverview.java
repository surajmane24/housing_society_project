package com.hsp.billing.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;

/**
 * The dues of today on the dashboard and under the report (F-012 F4 to F6). Every line is the summary of the dues list with one filter.
 *
 * @param total   every flat that owes money
 * @param overdue the defaulters list
 * @param bands   the defaulters list by the days overdue of the oldest due, always all four; together they are {@code overdue}
 * @param advance the flats that have paid ahead
 */
public record DuesOverview(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) FlatsAndAmount total,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) FlatsAndAmount overdue,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<BandRow> bands,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) FlatsAndAmount advance) {

    @Schema(name = "DuesFlatsAndAmount")
    public record FlatsAndAmount(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long flats,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal amount) {

        /** No amount in a log. */
        @Override
        public String toString() {
            return "FlatsAndAmount";
        }
    }

    @Schema(name = "DuesBandRow")
    public record BandRow(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) OverdueBand band,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long flats,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal amount) {

        /** No amount in a log. */
        @Override
        public String toString() {
            return "BandRow[" + band + "]";
        }
    }
}
