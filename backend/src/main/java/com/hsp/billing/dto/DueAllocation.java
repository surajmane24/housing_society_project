package com.hsp.billing.dto;

import com.hsp.billing.entity.BillKind;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

/**
 * One row of the use of a payment: the opening dues, one bill (charges and late fee added), or the advance. {@code duesBefore} is
 * the day after "As on" for opening dues. {@code outstandingAfter} is set only in the preview.
 * A one-time bill has a {@code title} and no month (F-006).
 */
public record DueAllocation(AllocationKind kind, LocalDate duesBefore, UUID billId, String billNumber, BillKind billKind, String title, YearMonth billingMonth, LocalDate dueDate,
        BigDecimal amount, BigDecimal outstandingAfter) {

    /** A row that is no due: the advance, or "Other dues of the flat". */
    public static DueAllocation of(AllocationKind kind, BigDecimal amount) {
        return new DueAllocation(kind, null, null, null, null, null, null, null, amount, null);
    }
}
