package com.hsp.billing.dto;

import com.hsp.billing.entity.PaymentMode;
import com.hsp.billing.entity.PaymentStatus;
import com.hsp.billing.entity.ReversalKind;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * A payment as the committee sees it. {@code receiptAllocations} is what the receipt shows (the money of this payment when it was
 * recorded, reversed or not); {@code currentUse} is where the money is now (null for a resident). {@code version} is null for a resident.
 */
public record PaymentDetails(UUID id, String receiptNumber, LocalDate receiptDate, LocalDate receivedOn, UUID flatId, String flatLabel, BigDecimal amount,
        PaymentMode mode, String reference, String chequeNumber, LocalDate chequeDate, String bankName, String receivedFrom, String remark, PaymentStatus status,
        String recordedByName, Instant recordedAt, List<DueAllocation> receiptAllocations, List<DueAllocation> currentUse, PaymentReversal reversal, Long version) {

    public record PaymentReversal(ReversalKind kind, String reason, Instant reversedAt, String reversedByName) {}
}
