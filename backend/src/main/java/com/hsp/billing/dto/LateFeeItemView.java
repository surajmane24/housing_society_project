package com.hsp.billing.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** One row of the breakdown of a "Late fee" line: the late bill, the days counted up to {@code countedTo}, and the amount (AC-11.1). {@code days} may be 0 for a fixed fee. */
public record LateFeeItemView(UUID lateBillId, String billNumber, int days, LocalDate countedTo, BigDecimal amount) {}
