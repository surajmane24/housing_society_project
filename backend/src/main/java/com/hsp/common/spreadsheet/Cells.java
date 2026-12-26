package com.hsp.common.spreadsheet;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Typed cells for a report (F-012 D-7, AC-8.2, 8.9): an amount, a count or a day is a number cell with its look, so that a person can add it up. {@code null}
 * stays an empty cell. A plain number, date or text without these methods is written as {@link SpreadsheetWriter} always did (the flat export and its import).
 */
public final class Cells {

    static final String MONEY_FORMAT = "#,##0.00";
    static final String COUNT_FORMAT = "0";
    static final String DATE_FORMAT = "dd-mmm-yyyy";

    /** A spreadsheet keeps 15 digits of a number: 13 before the point and the two paise. */
    private static final BigDecimal TOO_LARGE = BigDecimal.TEN.pow(13);

    record Money(BigDecimal amount) {}

    record Count(long number) {}

    record Day(LocalDate date) {}

    record Bold(Object value) {}

    private Cells() {}

    /** @throws IllegalArgumentException for more than two decimals or 14 digits before the point: a paisa could be lost without anybody seeing it */
    public static Object money(BigDecimal amount) {
        if (amount == null) {
            return null;
        }
        if (amount.scale() > 2 || amount.abs().compareTo(TOO_LARGE) >= 0) {
            throw new IllegalArgumentException("An amount that a spreadsheet cannot hold to the paisa");
        }
        return new Money(amount);
    }

    public static Object count(long number) {
        return new Count(number);
    }

    public static Object date(LocalDate date) {
        return date == null ? null : new Day(date);
    }

    /** A text, or one of the cells above, in bold. A text that a spreadsheet could run is quoted all the same. */
    public static Object bold(Object value) {
        return value == null || value instanceof Bold ? value : new Bold(value);
    }
}
