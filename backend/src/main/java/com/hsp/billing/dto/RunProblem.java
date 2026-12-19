package com.hsp.billing.dto;

import java.math.BigDecimal;
import java.util.UUID;

/** A flat for which generating would fail (code {@code TOTAL_TOO_LARGE}); the preview shows it in red. */
public record RunProblem(UUID flatId, String label, String code, BigDecimal total) {}
