package com.hsp.statement.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/**
 * What pressing "Record" would do now (AC-7.2).
 *
 * @param stamp stands for exactly these lines, flats and amounts; sent back with the press
 */
public record RecordSummary(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int payments,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int lines,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal total,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int flats,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String stamp) {}
