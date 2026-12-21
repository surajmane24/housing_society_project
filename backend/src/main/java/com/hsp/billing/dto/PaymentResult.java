package com.hsp.billing.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** The saved payment and the late-fee hints of AC-12.5 ({@code billId} is the bill that holds the late fee). */
public record PaymentResult(PaymentDetails payment, List<LateFeeHint> lateFeeHints) {

    public record LateFeeHint(UUID billId, String billNumber, BigDecimal amount) {}
}
