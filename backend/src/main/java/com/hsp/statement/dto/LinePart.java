package com.hsp.statement.dto;

import com.hsp.statement.entity.PartStatus;
import java.math.BigDecimal;
import java.util.UUID;

/** The share of one flat in a line; with a payment once it was recorded, also when that was reversed later. */
public record LinePart(StatementFlat flat, BigDecimal amount, PartStatus status, String receiptNumber, UUID paymentId) {}
