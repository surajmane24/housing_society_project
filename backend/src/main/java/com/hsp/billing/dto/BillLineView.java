package com.hsp.billing.dto;

import com.hsp.billing.entity.ChargeMethod;
import java.math.BigDecimal;

public record BillLineView(int lineNo, String headName, ChargeMethod method, BigDecimal rate, BigDecimal quantity, BigDecimal amount) {}
