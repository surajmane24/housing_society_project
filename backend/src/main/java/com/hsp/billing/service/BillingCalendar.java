package com.hsp.billing.service;

import com.hsp.billing.entity.BillKind;
import com.hsp.billing.repository.BillRepository;
import com.hsp.billing.repository.BillingSettingsRepository;
import com.hsp.common.time.BusinessTime;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Months of billing (D-9, D-10, BR-14). Months are {@code LocalDate} of day 1 in entities and {@code YearMonth} in DTOs. The
 * rules are static and pure so that they are tested with fixed dates; the component adds the clock and the stored facts.
 */
@Component
public class BillingCalendar {

    private final Clock clock;
    private final BillRepository bills;
    private final BillingSettingsRepository settings;

    public BillingCalendar(Clock clock, BillRepository bills, BillingSettingsRepository settings) {
        this.clock = clock;
        this.bills = bills;
        this.settings = settings;
    }

    public static LocalDate toDate(YearMonth month) {
        return month.atDay(1);
    }

    /** The month of a date; null for null: a one-time bill has no billing month (F-006 D-5). */
    public static YearMonth toMonth(LocalDate date) {
        return date == null ? null : YearMonth.from(date);
    }

    /** The current month in IST, as day 1. */
    public LocalDate currentMonth() {
        return BusinessTime.today(clock).withDayOfMonth(1);
    }

    /** D-10: the latest billing month of any monthly bill + 1; no bill: the first billing month; none: the current month. */
    public static LocalDate firstOpenMonth(LocalDate latestBilled, LocalDate firstBillingMonth, LocalDate currentMonth) {
        if (latestBilled != null) {
            return latestBilled.plusMonths(1);
        }
        return firstBillingMonth != null ? firstBillingMonth : currentMonth;
    }

    /** Generate window (AC-9.4): first billing month up to the current month. Preview may look one month further. */
    public static boolean inGenerateWindow(LocalDate month, LocalDate firstBillingMonth, LocalDate currentMonth) {
        return firstBillingMonth != null && !month.isBefore(firstBillingMonth) && !month.isAfter(currentMonth);
    }

    public static boolean inPreviewWindow(LocalDate month, LocalDate firstBillingMonth, LocalDate currentMonth) {
        return firstBillingMonth != null && !month.isBefore(firstBillingMonth) && !month.isAfter(currentMonth.plusMonths(1));
    }

    /** D-10 with the stored facts (needs the society bound). */
    @Transactional(readOnly = true)
    public LocalDate firstOpenMonth() {
        return firstOpenMonth(bills.latestMonth(BillKind.MONTHLY).orElse(null), settings.findFirstBy().map(s -> s.getFirstBillingMonth()).orElse(null),
                currentMonth());
    }

    /** The latest month that has any monthly bill, or null. One-time bills do not count (F-006 AC-8.7). */
    @Transactional(readOnly = true)
    public LocalDate billedUpTo() {
        return bills.latestMonth(BillKind.MONTHLY).orElse(null);
    }
}
