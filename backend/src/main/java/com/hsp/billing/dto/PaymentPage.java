package com.hsp.billing.dto;

import java.math.BigDecimal;
import java.util.List;

/** {@code liveCount} and {@code liveTotal} cover everything the filter finds, reversed payments left out (AC-6.2). */
public record PaymentPage(List<PaymentListItem> items, int page, int size, long totalItems, long liveCount, BigDecimal liveTotal) {}
