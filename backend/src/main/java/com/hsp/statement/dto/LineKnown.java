package com.hsp.statement.dto;

import com.hsp.statement.matching.MatchResult;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * A payment that is, or may be, this line (design 13.8). No text of a bank in it.
 *
 * @param otherLine only when the same reference stands on another line of the bank account; then the payment may be missing
 */
public record LineKnown(MatchResult.Why why, UUID paymentId, String receiptNumber, String flatLabel, BigDecimal amount, LocalDate receivedOn, OtherLine otherLine) {

    public record OtherLine(UUID lineId, UUID statementId, LocalDate date, int rowNumber) {}
}
