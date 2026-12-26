package com.hsp.common.time;

import com.hsp.common.error.FieldViolation;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** The check of a "from" and a "to" day of a list filter, both included and both optional. */
public final class DayRange {

    /** Nothing in HSP is older or younger; a day far outside would not fit into a column of the database. */
    private static final LocalDate FIRST_DAY = LocalDate.of(2000, 1, 1);
    private static final LocalDate LAST_DAY = LocalDate.of(2099, 12, 31);

    private DayRange() {}

    /** Adds a violation for a day that is out of bounds, and for a "to" that is before "from". */
    public static void check(List<FieldViolation> v, String fromField, LocalDate from, String toField, LocalDate to) {
        checkDay(v, fromField, from, FIRST_DAY);
        checkDay(v, toField, to, from == null || from.isAfter(LAST_DAY) || from.isBefore(FIRST_DAY) ? FIRST_DAY : from);
    }

    private static void checkDay(List<FieldViolation> v, String field, LocalDate day, LocalDate min) {
        if (day != null && (day.isBefore(min) || day.isAfter(LAST_DAY))) {
            v.add(new FieldViolation(field, "validation.dateRange", Map.of("min", min.toString(), "max", LAST_DAY.toString())));
        }
    }
}
