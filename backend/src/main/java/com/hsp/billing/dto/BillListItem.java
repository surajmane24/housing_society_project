package com.hsp.billing.dto;

import com.hsp.billing.entity.BillKind;
import com.hsp.billing.entity.BillStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

/** {@code title} is the title of the one-time charge, null for a monthly bill; {@code billingMonth} is null for a one-time bill. */
public record BillListItem(UUID id, String billNumber, BillKind kind, String title, UUID flatId, String flatLabel, List<String> billedTo,
        @Schema(type = "string", pattern = "^[0-9]{4}-(0[1-9]|1[0-2])$", example = "2026-12") YearMonth billingMonth, LocalDate billDate, LocalDate dueDate,
        BigDecimal total, BillStatus status, BillPaymentStatus paymentStatus, boolean overdue, BigDecimal outstanding) {}
