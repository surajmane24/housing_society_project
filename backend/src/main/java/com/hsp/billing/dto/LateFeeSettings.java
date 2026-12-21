package com.hsp.billing.dto;

import com.hsp.billing.entity.LateFeeMethod;
import java.math.BigDecimal;

/**
 * A late-fee rule (F-005 E10): the society's setting, or the rule copied onto a bill. Values that do not belong to the method are null:
 * OFF has none, SIMPLE_INTEREST has {@code rate} and {@code graceDays}, FIXED_AMOUNT has {@code amount} and {@code graceDays}.
 */
public record LateFeeSettings(LateFeeMethod method, BigDecimal rate, BigDecimal amount, Integer graceDays) {

    public static LateFeeSettings off() {
        return new LateFeeSettings(LateFeeMethod.OFF, null, null, null);
    }
}
