package com.hsp.billing.dto;

import java.math.BigDecimal;
import java.util.List;

/** The dues list with the totals of everything the filter finds, not only of the page (AC-9.3). */
public record DuesPage(List<DuesListItem> items, int page, int size, long totalItems, BigDecimal totalDues, BigDecimal totalOverdue, BigDecimal totalAdvance) {}
