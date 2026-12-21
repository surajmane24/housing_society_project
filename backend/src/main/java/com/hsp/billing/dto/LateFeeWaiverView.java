package com.hsp.billing.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** The waiver of the late fee of a bill (AC-12.1). */
public record LateFeeWaiverView(BigDecimal amount, String reason, Instant waivedAt, String waivedByName) {}
