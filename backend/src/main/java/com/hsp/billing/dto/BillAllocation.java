package com.hsp.billing.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Money that settles a bill now: a payment (receipt number and date) or the opening advance of the flat. */
public record BillAllocation(Source source, UUID paymentId, String receiptNumber, LocalDate receivedOn, BigDecimal amount) {

    public enum Source { PAYMENT, OPENING_ADVANCE }
}
