package com.hsp.billing.dto;

import java.math.BigDecimal;
import java.util.List;

/** A page of bills; {@code liveTotal} is the sum of the Issued bills that match the filters, on every page (AC-12.1); {@code outstandingTotal} is what is still unpaid on them (F-005 AC-7.2). */
public record BillPage(List<BillListItem> items, int page, int size, long totalItems, BigDecimal liveTotal, BigDecimal outstandingTotal) {}
