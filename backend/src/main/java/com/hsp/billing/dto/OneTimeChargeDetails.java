package com.hsp.billing.dto;

import com.hsp.billing.entity.AppliesTo;
import com.hsp.billing.entity.ChargeCategory;
import com.hsp.billing.entity.ChargeMethod;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** One one-time charge for the committee (F-006 S-44). The counts, {@code liveTotal} and {@code outstanding} are read from its bills and the ledger. */
public record OneTimeChargeDetails(UUID id, String title, ChargeCategory category, LocalDate chargeDate, LocalDate dueDate, int flatCount, BigDecimal total, ChargeStatus status,
        String issuedByName, Instant issuedAt, String description, ChargeMethod method, BigDecimal rate, AppliesTo appliesTo, int liveBills, int cancelledBills,
        BigDecimal liveTotal, BigDecimal outstanding, ChargeCancellation cancellation) {}
