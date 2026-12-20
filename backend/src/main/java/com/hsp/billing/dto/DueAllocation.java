package com.hsp.billing.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

/**
 * One row of the use of a payment: the opening dues, one bill (charges and late fee added), or the advance. {@code duesBefore} is
 * the day after "As on" for opening dues. {@code outstandingAfter} is set only in the preview.
 */
public record DueAllocation(AllocationKind kind, LocalDate duesBefore, UUID billId, String billNumber, YearMonth billingMonth, LocalDate dueDate,
        BigDecimal amount, BigDecimal outstandingAfter) {}
