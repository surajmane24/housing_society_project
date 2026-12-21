package com.hsp.billing.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * What is paid on a live bill (null on a cancelled bill). {@code allocations} are the live allocations now; {@code earlierPayments}
 * is one sum for money a resident may not see in detail (null for the committee).
 */
public record BillSettlement(BillPaymentStatus paymentStatus, boolean overdue, BigDecimal outstanding, boolean lateFeeWaived, List<BillAllocation> allocations,
        BigDecimal earlierPayments) {}
