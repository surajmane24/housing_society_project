package com.hsp.billing.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** The account of one flat: what it owes, what is overdue, the advance, and the open dues in the order they are settled. */
public record FlatAccount(UUID flatId, String flatLabel, String societyName, String primaryOwnerName, BigDecimal totalDues, BigDecimal overdueAmount,
        BigDecimal advance, LocalDate oldestDueDate, int daysOverdue, List<OpenDue> dues,
        @io.swagger.v3.oas.annotations.media.Schema(nullable = true, requiredMode = io.swagger.v3.oas.annotations.media.Schema.RequiredMode.NOT_REQUIRED) LastReminder lastReminder) {

    /** F-010 AC-13.6: the last Dues reminder that reached somebody: when, and how many people. No names. */
    public record LastReminder(@io.swagger.v3.oas.annotations.media.Schema(requiredMode = io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED) java.time.Instant at,
            @io.swagger.v3.oas.annotations.media.Schema(requiredMode = io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED) int recipients) {}
}
