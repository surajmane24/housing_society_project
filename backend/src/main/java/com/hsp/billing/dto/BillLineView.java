package com.hsp.billing.dto;

import com.hsp.billing.entity.BillLineSource;
import com.hsp.billing.entity.ChargeMethod;
import java.math.BigDecimal;

/** A line of a bill. A PENALTY line (the late fee) has no method, rate or quantity: screens show it by {@code source}, not by its name. */
public record BillLineView(int lineNo, String headName, ChargeMethod method, BigDecimal rate, BigDecimal quantity, BigDecimal amount, BillLineSource source) {}
