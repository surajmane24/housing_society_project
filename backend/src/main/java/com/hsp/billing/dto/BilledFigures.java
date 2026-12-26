package com.hsp.billing.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/**
 * The live bills with a bill date in a period (F-012 F1, F2).
 *
 * @param total       with their late fees; a waived late fee does not lower it
 * @param outstanding what is still unpaid on these bills today
 */
public record BilledFigures(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal total,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal monthly,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal oneTime,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal outstanding) {

    /** No amount in a log. */
    @Override
    public String toString() {
        return "BilledFigures";
    }
}
