package com.hsp.statement.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;

/** AC-3.1, AC-4.1. {@code alreadyKnown + newLines} is {@code moneyIn}. */
public record ReadCounts(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int rowsRead,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int moneyIn,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal moneyInSum,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int moneyOut,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal moneyOutSum,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<SkippedRows> skipped,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int alreadyKnown,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int newLines) {}
