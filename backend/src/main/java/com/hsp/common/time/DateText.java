package com.hsp.common.time;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Dates as people read them on the server (PDFs, messages): {@code 16-Dec-2026}, {@code 16-Dec-2026 14:05} (India time) and
 * {@code Dec 2026}, with English month abbreviations in every language, the same as {@code formatDateOnly} of the front-end (shared
 * fixture {@code test-fixtures/format-cases.json}, AC-2.3). Moved here from {@code DocumentService} (F-010 design 1).
 */
public final class DateText {

    public static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH);
    public static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd-MMM-yyyy HH:mm", Locale.ENGLISH);
    public static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);

    private DateText() {}

    public static String date(LocalDate date) {
        return DATE.format(date);
    }

    /** The instant in India time. */
    public static String dateTime(Instant at) {
        return DATE_TIME.format(at.atZone(BusinessTime.ASIA_KOLKATA));
    }

    public static String month(YearMonth month) {
        return MONTH.format(month);
    }
}
