package com.hsp.billing.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** One flat of the dues list (F-005 E9). {@code oldestDueDate} and {@code daysOverdue} are null and 0 for a flat that only has an advance. */
public record DuesListItem(UUID flatId, String flatLabel, String primaryOwnerName, BigDecimal openingDues, BigDecimal billsOutstanding, BigDecimal totalDues,
        BigDecimal overdueAmount, LocalDate oldestDueDate, int daysOverdue, BigDecimal advance) {}
