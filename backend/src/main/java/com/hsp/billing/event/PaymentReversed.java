package com.hsp.billing.event;

import com.hsp.billing.entity.ReversalKind;
import java.util.UUID;

/**
 * Published by {@code PaymentService.reverse} in its transaction, after the ledger gave the money back: a listener that fails undoes the reversal. The billing lock is held, so a listener asks for no
 * other lock of the society here: it took it at {@link PaymentReversalStarts}.
 * For what knows which payment came from where (F-012.1 US-9: the line of a bank statement opens again). No reason and no name.
 */
public record PaymentReversed(UUID paymentId, ReversalKind kind, String receiptNumber) {}
