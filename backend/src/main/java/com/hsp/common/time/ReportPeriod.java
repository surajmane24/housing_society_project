package com.hsp.common.time;

import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.ValidationFailedException;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The month or financial year of a figure or a report (F-012 AC-3.7, RF-5), always in Asia/Kolkata. The one place that knows how far back a period may be
 * chosen: the 60 months that end with the current month, and every financial year with a month among them.
 *
 * @param value {@code 2026-12} or {@code 2026-27}
 * @param from  the first day; {@code to}: the last day, included
 */
public record ReportPeriod(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Kind kind,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String value,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LocalDate from,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LocalDate to) {

    public enum Kind {
        MONTH,
        FINANCIAL_YEAR
    }

    private static final int MONTHS = 60;
    private static final Pattern YEAR = Pattern.compile("(\\d{4})-\\d{2}");

    /** The month the clock shows in India. */
    public static YearMonth currentMonth(Clock clock) {
        return YearMonth.from(BusinessTime.today(clock));
    }

    /**
     * @param month null: the current month
     * @throws ValidationFailedException for a month of the future or more than 59 months back
     */
    public static ReportPeriod month(YearMonth month, Clock clock) {
        YearMonth last = currentMonth(clock);
        YearMonth first = first(last);
        YearMonth m = month == null ? last : month;
        if (m.isBefore(first) || m.isAfter(last)) {
            throw invalid(new FieldViolation("month", "validation.monthRange", Map.of("min", first.toString(), "max", last.toString())));
        }
        return new ReportPeriod(Kind.MONTH, m.toString(), m.atDay(1), m.atEndOfMonth());
    }

    /**
     * @param year for example {@code 2026-27}; null: the current one
     * @throws ValidationFailedException for a text that is no financial year, and for a year without a month that can be chosen
     */
    public static ReportPeriod financialYear(String year, Clock clock) {
        FieldViolation problem = problemOfFinancialYear(year, clock);
        if (problem != null) {
            throw invalid(problem);
        }
        LocalDate from = year == null ? FinancialYear.firstDay(BusinessTime.today(clock)) : firstDay(year);
        return new ReportPeriod(Kind.FINANCIAL_YEAR, FinancialYear.of(from), from, from.plusYears(1).minusDays(1));
    }

    /** Exactly one of the two, or none for the current month. */
    public static ReportPeriod of(YearMonth month, String financialYear, Clock clock) {
        if (month != null && financialYear != null) {
            throw invalid(onlyOne());
        }
        return financialYear == null ? month(month, clock) : financialYear(financialYear, clock);
    }

    /** For a filter that lists all its wrong fields at once. Null: the year can be chosen, or there is none. */
    public static FieldViolation problemOfFinancialYear(String year, Clock clock) {
        if (year == null) {
            return null;
        }
        LocalDate min = FinancialYear.firstDay(first(currentMonth(clock)).atDay(1));
        LocalDate max = FinancialYear.firstDay(BusinessTime.today(clock));
        LocalDate from = firstDay(year);
        return from != null && !from.isBefore(min) && !from.isAfter(max) ? null
                : new FieldViolation("financialYear", "validation.financialYearRange", Map.of("min", FinancialYear.of(min), "max", FinancialYear.of(max)));
    }

    /** A month and a financial year were both given. */
    public static FieldViolation onlyOne() {
        return new FieldViolation("financialYear", "validation.onePeriod");
    }

    /** The months of the period up to the current one: a year that is not over has fewer than twelve. */
    public List<YearMonth> months(Clock clock) {
        YearMonth end = YearMonth.from(to);
        YearMonth now = currentMonth(clock);
        YearMonth last = end.isAfter(now) ? now : end;
        return java.util.stream.Stream.iterate(YearMonth.from(from), m -> !m.isAfter(last), m -> m.plusMonths(1)).toList();
    }

    private static YearMonth first(YearMonth last) {
        return last.minusMonths(MONTHS - 1L);
    }

    /** Null for a text that is no financial year, such as {@code 2026-28}. */
    private static LocalDate firstDay(String year) {
        Matcher m = YEAR.matcher(year);
        if (!m.matches()) {
            return null;
        }
        LocalDate from = LocalDate.of(Integer.parseInt(m.group(1)), 4, 1);
        return FinancialYear.of(from).equals(year) ? from : null;
    }

    private static ValidationFailedException invalid(FieldViolation problem) {
        return new ValidationFailedException("The period of a report is not valid", List.of(problem));
    }
}
