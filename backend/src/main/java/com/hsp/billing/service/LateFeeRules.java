package com.hsp.billing.service;

import com.hsp.billing.dto.LateFeeSettings;
import com.hsp.billing.entity.LateFeeMethod;
import com.hsp.common.error.FieldViolation;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The limits of a late-fee rule (F-005 AC-10.2 to 10.4), the same as the CHECKs of V17. Pure; every error is returned at once. */
public final class LateFeeRules {

    public static final BigDecimal RATE_MIN = new BigDecimal("0.01");
    public static final BigDecimal RATE_MAX = new BigDecimal("21.00");
    public static final BigDecimal AMOUNT_MIN = new BigDecimal("1.00");
    public static final BigDecimal AMOUNT_MAX = new BigDecimal("5000.00");
    public static final int GRACE_MAX = 30;

    private LateFeeRules() {}

    /** @param prefix the field prefix of the form, for example {@code lateFee} */
    public static List<FieldViolation> validate(LateFeeSettings s, String prefix) {
        List<FieldViolation> v = new ArrayList<>();
        if (s.method() == null) {
            v.add(new FieldViolation(prefix + ".method", "validation.required"));
            return v;
        }
        switch (s.method()) {
            case OFF -> {
                notForMethod(v, prefix, "rate", s.rate() != null);
                notForMethod(v, prefix, "amount", s.amount() != null);
                notForMethod(v, prefix, "graceDays", s.graceDays() != null);
            }
            case SIMPLE_INTEREST -> {
                notForMethod(v, prefix, "amount", s.amount() != null);
                if (s.rate() == null) {
                    v.add(new FieldViolation(prefix + ".rate", "validation.required"));
                } else if (s.rate().scale() > 2 && s.rate().stripTrailingZeros().scale() > 2 || s.rate().compareTo(RATE_MIN) < 0 || s.rate().compareTo(RATE_MAX) > 0) {
                    v.add(new FieldViolation(prefix + ".rate", "validation.lateFeeRate", Map.of("min", RATE_MIN.toPlainString(), "max", RATE_MAX.toPlainString())));
                }
                grace(v, prefix, s.graceDays());
            }
            case FIXED_AMOUNT -> {
                notForMethod(v, prefix, "rate", s.rate() != null);
                if (s.amount() == null) {
                    v.add(new FieldViolation(prefix + ".amount", "validation.required"));
                } else if (s.amount().stripTrailingZeros().scale() > 2 || s.amount().compareTo(AMOUNT_MIN) < 0 || s.amount().compareTo(AMOUNT_MAX) > 0) {
                    v.add(new FieldViolation(prefix + ".amount", "validation.lateFeeAmount", Map.of("min", AMOUNT_MIN.toPlainString(), "max", AMOUNT_MAX.toPlainString())));
                }
                grace(v, prefix, s.graceDays());
            }
        }
        return v;
    }

    private static void notForMethod(List<FieldViolation> v, String prefix, String field, boolean present) {
        if (present) {
            v.add(new FieldViolation(prefix + "." + field, "validation.lateFeeNotForMethod"));
        }
    }

    private static void grace(List<FieldViolation> v, String prefix, Integer days) {
        if (days == null) {
            v.add(new FieldViolation(prefix + ".graceDays", "validation.required"));
        } else if (days < 0 || days > GRACE_MAX) {
            v.add(new FieldViolation(prefix + ".graceDays", "validation.lateFeeGrace", Map.of("min", 0, "max", GRACE_MAX)));
        }
    }

    /** The rule with its numbers at the scale the database stores (2 decimals); only call after {@link #validate} found nothing. */
    public static LateFeeSettings normalize(LateFeeSettings s) {
        if (s.method() == LateFeeMethod.OFF) {
            return LateFeeSettings.off();
        }
        return new LateFeeSettings(s.method(), s.rate() == null ? null : s.rate().setScale(2), s.amount() == null ? null : s.amount().setScale(2), s.graceDays());
    }
}
