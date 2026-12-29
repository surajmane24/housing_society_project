package com.hsp.billing.service;

import com.hsp.billing.dto.OneTimeChargeForm;
import com.hsp.billing.entity.AppliesTo;
import com.hsp.billing.entity.ChargeMethod;
import com.hsp.common.error.FieldViolation;
import com.hsp.common.text.TextRules;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/** Pure checks of a one-time charge (F-006 design 3.3), with the same keys as the front-end. {@link #clean} first, then {@link #validate}. Lengths are characters, as the database counts them (B-050). */
public final class OneTimeChargeRules {

    public static final BigDecimal MIN = new BigDecimal("0.01");
    public static final int TITLE_MIN = 3;
    public static final int TITLE_MAX = 60;
    public static final int DESCRIPTION_MAX = 200;
    public static final int MAX_DUE_DAYS = 60;
    public static final int MAX_FLATS = 5000;

    private OneTimeChargeRules() {}

    /** The upper limit of the amount per flat, or of the rate per sq.ft (BR-5). */
    public static BigDecimal maxOf(ChargeMethod method) {
        return method == ChargeMethod.PER_SQFT ? new BigDecimal("1000.00") : BillingPlanner.MAX_TOTAL;
    }

    public static ChargeCommand clean(OneTimeChargeForm f) {
        String description = TextRules.strip(f.description());
        BigDecimal rate = f.rate() != null && f.rate().scale() < 2 ? f.rate().setScale(2, RoundingMode.UNNECESSARY) : f.rate();
        return new ChargeCommand(TextRules.strip(f.title()), f.category(), description == null || description.isEmpty() ? null : description, f.method(), rate, f.appliesTo(),
                f.flatIds() == null ? List.of() : new ArrayList<>(f.flatIds()), f.dueDate());
    }

    /**
     * Every field error at once; whether the flats exist is checked by the planner.
     *
     * @param prefix the field prefix, {@code "charge."} when the form is nested in the request, else empty
     */
    public static List<FieldViolation> validate(ChargeCommand c, LocalDate today, String prefix) {
        List<FieldViolation> v = new ArrayList<>();
        if (c.title() == null || c.title().isEmpty()) {
            v.add(required(prefix, "title"));
        } else if (TextRules.length(c.title()) < TITLE_MIN || TextRules.length(c.title()) > TITLE_MAX) {
            v.add(FieldViolation.size(prefix + "title", TITLE_MIN, TITLE_MAX));
        }
        if (c.category() == null) {
            v.add(required(prefix, "category"));
        }
        if (c.description() != null && TextRules.length(c.description()) > DESCRIPTION_MAX) {
            v.add(FieldViolation.size(prefix + "description", 0, DESCRIPTION_MAX));
        }
        if (c.method() == null) {
            v.add(required(prefix, "method"));
        } else if (c.method() == ChargeMethod.PER_UNIT) {
            v.add(new FieldViolation(prefix + "method", "validation.methodNotAllowed"));
        }
        rate(v, c, prefix);
        if (c.dueDate() == null) {
            v.add(required(prefix, "dueDate"));
        } else if (c.dueDate().isBefore(today) || c.dueDate().isAfter(today.plusDays(MAX_DUE_DAYS))) {
            v.add(new FieldViolation(prefix + "dueDate", "validation.dateRange", Map.of("min", today.toString(), "max", today.plusDays(MAX_DUE_DAYS).toString())));
        }
        flats(v, c, prefix);
        return v;
    }

    private static void rate(List<FieldViolation> v, ChargeCommand c, String prefix) {
        if (c.rate() == null) {
            v.add(required(prefix, "rate"));
        } else if (c.rate().stripTrailingZeros().scale() > 2) {
            v.add(new FieldViolation(prefix + "rate", "validation.money"));
        } else if (c.method() == ChargeMethod.FIXED_PER_FLAT || c.method() == ChargeMethod.PER_SQFT) {
            BigDecimal max = maxOf(c.method());
            if (c.rate().compareTo(MIN) < 0 || c.rate().compareTo(max) > 0) {
                v.add(new FieldViolation(prefix + "rate", "validation.rateRange", Map.of("min", MIN.toPlainString(), "max", max.toPlainString())));
            }
        }
    }

    private static void flats(List<FieldViolation> v, ChargeCommand c, String prefix) {
        if (c.appliesTo() == null) {
            v.add(required(prefix, "appliesTo"));
        } else if (c.appliesTo() == AppliesTo.RENTED_FLATS) {
            v.add(new FieldViolation(prefix + "appliesTo", "validation.appliesToNotAllowed"));
        } else if (c.appliesTo() == AppliesTo.ALL_FLATS) {
            if (!c.flatIds().isEmpty()) {
                v.add(new FieldViolation(prefix + "flatIds", "validation.flatsNotForAll"));
            }
        } else if (c.flatIds().isEmpty()) {
            v.add(new FieldViolation(prefix + "flatIds", "validation.flatsRequired"));
        } else if (c.flatIds().size() > MAX_FLATS) {
            v.add(FieldViolation.size(prefix + "flatIds", 1, MAX_FLATS));
        } else if (new HashSet<>(c.flatIds()).size() != c.flatIds().size()) {
            v.add(new FieldViolation(prefix + "flatIds", "validation.duplicate"));
        }
    }

    private static FieldViolation required(String prefix, String field) {
        return new FieldViolation(prefix + field, "validation.required");
    }
}
