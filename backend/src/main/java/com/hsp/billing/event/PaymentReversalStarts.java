package com.hsp.billing.event;

/**
 * The first thing {@code PaymentService.reverse} does in its transaction, before it asks for the billing lock (ADR-013, remark of 2027-01-02). Whoever keeps something that
 * {@link PaymentReversed} changes takes his own lock here, so the reversal waits for it while it holds nothing that a payment needs. It carries nothing, because nothing is read
 * yet, and a listener reads nothing either.
 */
public record PaymentReversalStarts() {}
