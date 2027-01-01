package com.hsp.statement.dto;

import com.hsp.statement.reading.ReadRow;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** AC-3.1: how many rows were left out for this reason, and the numbers of the first ten. */
public record SkippedRows(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ReadRow.Problem reason,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int rows,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<Integer> firstRowNumbers) {}
