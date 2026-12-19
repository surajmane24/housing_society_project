package com.hsp.billing.dto;

import com.hsp.billing.entity.ChargeMethod;
import java.math.BigDecimal;
import java.util.UUID;

/** One line of a bill as planned or issued; {@code quantity} is 1.00 for Fixed per flat, the area for Per sq.ft, the units for Per unit. */
public record PreviewLine(int lineNo, UUID headId, String headName, ChargeMethod method, BigDecimal rate, BigDecimal quantity, BigDecimal amount) {}
