package com.hsp.billing.dto;

import com.hsp.billing.entity.PaymentMode;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** A payment that is not reversed, for the question "is this money in the books already?" (F-012.1 US-4). Not an answer of the API. */
public record LivePayment(UUID id, UUID flatId, String flatLabel, String receiptNumber, BigDecimal amount, LocalDate receivedOn, Instant recordedAt, PaymentMode mode, String reference, String chequeNumber) {}
