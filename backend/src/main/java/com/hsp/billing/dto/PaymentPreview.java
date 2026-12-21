package com.hsp.billing.dto;

import java.math.BigDecimal;
import java.util.List;

/** How an amount would be used right now (nothing is saved). */
public record PaymentPreview(List<DueAllocation> allocations, BigDecimal advance, BigDecimal duesAfter) {}
