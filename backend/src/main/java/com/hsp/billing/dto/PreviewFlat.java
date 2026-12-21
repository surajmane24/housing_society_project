package com.hsp.billing.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** One flat of a preview. {@code total} includes {@code lateFee} (null when the flat has none). */
public record PreviewFlat(UUID flatId, String label, List<String> billedTo, BigDecimal total, List<PreviewLine> lines, BigDecimal lateFee) {}
