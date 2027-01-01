package com.hsp.statement.dto;

import com.hsp.common.error.ErrorCode;
import com.hsp.statement.entity.RunOutcome;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * How far a record run is. The first three figures are what was confirmed, the others are counted from the lines.
 *
 * @param failedLines each of them has a reason
 * @param otherLines lines that are no longer of this run: another run took them over, or somebody else recorded them (no failure)
 * @param changedLines lines that a person or the matching changed while they waited in the run; they are not recorded and have no reason (A-10)
 * @param stopped the step ended early and nothing was lost, "Continue" goes on; null otherwise
 * @param results the lines of this step; empty when the run is only read
 */
public record RecordRun(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID statementId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int lines,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int payments,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal total,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int recordedLines,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int recordedPayments,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal recordedTotal,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int failedLines,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int otherLines,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int changedLines,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int remaining,
        RunStop stopped,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean finished,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<LineResult> results) {

    /** @param code the error code of F-005 for {@code PAYMENT_RULE} */
    public record LineResult(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID lineId,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) RunOutcome outcome,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<String> receiptNumbers,
            LineFailure reason,
            ErrorCode code) {}
}
