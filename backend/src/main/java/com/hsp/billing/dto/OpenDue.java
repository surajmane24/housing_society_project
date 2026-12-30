package com.hsp.billing.dto;

import com.hsp.billing.entity.BillKind;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

/** One open due of a flat: opening dues or a bill, in the order of BR-3. A one-time bill has a {@code title} and no month (F-006). {@code paymentStatus}: UNPAID or PARTLY_PAID (B-043). */
public record OpenDue(AllocationKind kind, LocalDate duesBefore, UUID billId, String billNumber, BillKind billKind, String title, YearMonth billingMonth, LocalDate dueDate, BigDecimal outstanding,
        boolean overdue, BillPaymentStatus paymentStatus) {}
