package com.hsp.billing.dto;

import com.hsp.billing.entity.ChargeMethod;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** One flat of a charge preview. {@code billedTo} is empty when no owner is recorded; {@code quantity} is 1.00 for Fixed per flat, else the area. */
public record ChargePreviewFlat(UUID flatId, String label, List<String> billedTo, ChargeMethod method, BigDecimal rate, BigDecimal quantity, BigDecimal amount) {}
