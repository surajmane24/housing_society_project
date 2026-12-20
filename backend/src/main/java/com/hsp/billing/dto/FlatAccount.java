package com.hsp.billing.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** The account of one flat: what it owes, what is overdue, the advance, and the open dues in the order they are settled. */
public record FlatAccount(UUID flatId, String flatLabel, String societyName, String primaryOwnerName, BigDecimal totalDues, BigDecimal overdueAmount,
        BigDecimal advance, LocalDate oldestDueDate, int daysOverdue, List<OpenDue> dues) {}
