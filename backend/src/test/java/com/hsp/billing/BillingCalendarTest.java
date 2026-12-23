package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.billing.service.BillingCalendar;
import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;

class BillingCalendarTest {

    static final LocalDate DEC = LocalDate.of(2026, 12, 1);

    @Test
    void firstOpenMonthIsTheMonthAfterTheLatestBill() {
        assertThat(BillingCalendar.firstOpenMonth(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 4, 1), DEC)).isEqualTo(DEC);
        assertThat(BillingCalendar.firstOpenMonth(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 4, 1), DEC)).isEqualTo(LocalDate.of(2027, 1, 1));
    }

    @Test
    void withoutABillItIsTheFirstBillingMonthThenTheCurrentMonth() {
        assertThat(BillingCalendar.firstOpenMonth(null, LocalDate.of(2026, 10, 1), DEC)).isEqualTo(LocalDate.of(2026, 10, 1));
        assertThat(BillingCalendar.firstOpenMonth(null, null, DEC)).isEqualTo(DEC);
    }

    @Test
    void generateWindowIsFirstMonthToCurrentMonth() {
        LocalDate first = LocalDate.of(2026, 10, 1);
        assertThat(BillingCalendar.inGenerateWindow(first, first, DEC)).isTrue();
        assertThat(BillingCalendar.inGenerateWindow(DEC, first, DEC)).isTrue();
        assertThat(BillingCalendar.inGenerateWindow(LocalDate.of(2026, 9, 1), first, DEC)).isFalse();
        assertThat(BillingCalendar.inGenerateWindow(LocalDate.of(2027, 1, 1), first, DEC)).isFalse();
        assertThat(BillingCalendar.inGenerateWindow(DEC, null, DEC)).isFalse();
    }

    @Test
    void previewMayLookOneMonthFurther() {
        LocalDate first = LocalDate.of(2026, 10, 1);
        assertThat(BillingCalendar.inPreviewWindow(LocalDate.of(2027, 1, 1), first, DEC)).isTrue();
        assertThat(BillingCalendar.inPreviewWindow(LocalDate.of(2027, 2, 1), first, DEC)).isFalse();
    }

    @Test
    void monthsConvertBothWays() {
        assertThat(BillingCalendar.toDate(YearMonth.of(2026, 12))).isEqualTo(DEC);
        assertThat(BillingCalendar.toMonth(DEC)).isEqualTo(YearMonth.of(2026, 12));
    }

    /** F-006 D-5: a one-time bill has no billing month; every place that prints a month gets null, never an exception. */
    @Test
    void aBillWithoutAMonthHasNoMonth() {
        assertThat(BillingCalendar.toMonth(null)).isNull();
    }
}
