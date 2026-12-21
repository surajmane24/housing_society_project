package com.hsp.billing.dto;

import java.math.BigDecimal;
import java.util.UUID;

/** A later bill that holds the late fee of this bill (AC-7.7); committee only. */
public record LateFeeElsewhere(UUID billId, String billNumber, BigDecimal amount) {}
