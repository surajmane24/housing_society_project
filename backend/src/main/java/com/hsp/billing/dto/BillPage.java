package com.hsp.billing.dto;

import java.math.BigDecimal;
import java.util.List;

/** A page of bills; {@code liveTotal} is the sum of the Issued bills that match the filters, on every page (AC-12.1). */
public record BillPage(List<BillListItem> items, int page, int size, long totalItems, BigDecimal liveTotal) {}
