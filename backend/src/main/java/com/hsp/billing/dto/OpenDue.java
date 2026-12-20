package com.hsp.billing.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

/** One open due of a flat: opening dues or a bill, in the order of BR-3. */
public record OpenDue(AllocationKind kind, LocalDate duesBefore, UUID billId, String billNumber, YearMonth billingMonth, LocalDate dueDate, BigDecimal outstanding,
        boolean overdue) {}
