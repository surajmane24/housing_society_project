package com.hsp.statement.dto;

import com.hsp.common.error.ErrorCode;
import com.hsp.statement.entity.RunOutcome;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * How far a record run is. The first three figures are what was confirmed, the others are counted from the lines.
 *
 * @param otherLines lines that are no longer of this run: another run took them over, or somebody else recorded them (no failure)
 * @param stopped {@code BILLING_BUSY}: the step ended early and nothing was lost, "Continue" goes on; null otherwise
 * @param results the lines of this step; empty when the run is only read
 */
public record RecordRun(UUID id, UUID statementId, int lines, int payments, BigDecimal total, int recordedLines, int recordedPayments, BigDecimal recordedTotal, int failedLines, int otherLines, int remaining,
        ErrorCode stopped, boolean finished, List<LineResult> results) {

    /** @param code the error code of F-005 for {@code PAYMENT_RULE} */
    public record LineResult(UUID lineId, RunOutcome outcome, List<String> receiptNumbers, LineFailure reason, ErrorCode code) {}
}
