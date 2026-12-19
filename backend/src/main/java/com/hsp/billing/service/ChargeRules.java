package com.hsp.billing.service;

import com.hsp.billing.dto.RateInput;
import com.hsp.billing.entity.AppliesTo;
import com.hsp.billing.entity.ChargeMethod;
import com.hsp.common.error.FieldViolation;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The rate rules of design 3.3 (BR-7), pure and static: field errors with the same keys as the front-end. */
public final class ChargeRules {

    public static final BigDecimal MIN = new BigDecimal("0.01");
    public static final int MAX_ACTIVE_HEADS = 30;

    private ChargeRules() {}

    /** The upper limit of one rate for a method. */
    public static BigDecimal maxOf(ChargeMethod method) {
        return switch (method) {
            case FIXED_PER_FLAT -> new BigDecimal("1000000.00");
            case PER_SQFT -> new BigDecimal("1000.00");
            case PER_UNIT -> new BigDecimal("100000.00");
        };
    }

    /** @param prefix the field prefix, {@code "rate."} when the rates are nested in the request, else empty */
    public static List<FieldViolation> checkRate(ChargeMethod method, RateInput rate, String prefix) {
        List<FieldViolation> out = new ArrayList<>();
        RateInput r = rate == null ? new RateInput(null, null, null) : rate;
        if (method == ChargeMethod.PER_UNIT) {
            if (r.unitRate() == null) {
                out.add(new FieldViolation(prefix + "unitRate", "validation.rateRequired"));
            } else {
                range(out, prefix + "unitRate", r.unitRate(), method);
            }
            notForMethod(out, prefix + "residentialRate", r.residentialRate());
            notForMethod(out, prefix + "commercialRate", r.commercialRate());
        } else {
            notForMethod(out, prefix + "unitRate", r.unitRate());
            if (r.residentialRate() == null && r.commercialRate() == null) {
                out.add(new FieldViolation(prefix + "residentialRate", "validation.rateRequired"));
            }
            if (r.residentialRate() != null) {
                range(out, prefix + "residentialRate", r.residentialRate(), method);
            }
            if (r.commercialRate() != null) {
                range(out, prefix + "commercialRate", r.commercialRate(), method);
            }
        }
        return out;
    }

    /** AC-5.5: a Per unit head applies to Selected flats only. */
    public static List<FieldViolation> checkAppliesTo(ChargeMethod method, AppliesTo appliesTo) {
        return method == ChargeMethod.PER_UNIT && appliesTo != AppliesTo.SELECTED_FLATS
                ? List.of(new FieldViolation("appliesTo", "validation.perUnitNeedsSelected")) : List.of();
    }

    private static void notForMethod(List<FieldViolation> out, String field, BigDecimal value) {
        if (value != null) {
            out.add(new FieldViolation(field, "validation.rateNotForMethod"));
        }
    }

    private static void range(List<FieldViolation> out, String field, BigDecimal value, ChargeMethod method) {
        BigDecimal max = maxOf(method);
        if (value.compareTo(MIN) < 0 || value.compareTo(max) > 0) {
            out.add(new FieldViolation(field, "validation.rateRange", Map.of("min", "0.01", "max", max.toPlainString())));
        }
    }
}
