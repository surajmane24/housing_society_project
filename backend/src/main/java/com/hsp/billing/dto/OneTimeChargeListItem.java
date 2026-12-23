package com.hsp.billing.dto;

import com.hsp.billing.entity.ChargeCategory;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** One row of the list of one-time charges (F-006 AC-4.1). {@code flatCount} and {@code total} are as issued; {@code status} is read from the bills. */
public record OneTimeChargeListItem(UUID id, String title, ChargeCategory category, LocalDate chargeDate, LocalDate dueDate, int flatCount, BigDecimal total,
        ChargeStatus status, String issuedByName, Instant issuedAt) {}
