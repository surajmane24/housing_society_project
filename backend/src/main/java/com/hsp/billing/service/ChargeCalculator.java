package com.hsp.billing.service;

import com.hsp.billing.entity.ChargeMethod;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Money of one line (ADR-013, design 5.3), pure and static: BigDecimal only, half up to the paisa, never a double (BR-10).
 * Fixed per flat: the rate. Per sq.ft: rate times area. Per unit: rate times units.
 */
public final class ChargeCalculator {

    private ChargeCalculator() {}

    /** @param quantity 1 for Fixed per flat, the area for Per sq.ft, the number of units for Per unit */
    public static BigDecimal amount(ChargeMethod method, BigDecimal rate, BigDecimal quantity) {
        return switch (method) {
            case FIXED_PER_FLAT -> rate.setScale(2, RoundingMode.HALF_UP);
            case PER_SQFT, PER_UNIT -> rate.multiply(quantity).setScale(2, RoundingMode.HALF_UP);
        };
    }
}
