package com.hsp.statement.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/** What pressing "Record" would do now (AC-7.1). {@code needReference}: lines that are ready but for a reference (AC-6.4). */
public record ReadyToRecord(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int payments,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal total,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int flats,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int needReference) {}
