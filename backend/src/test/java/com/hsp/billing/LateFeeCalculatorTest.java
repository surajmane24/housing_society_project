package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.billing.entity.LateFeeMethod;
import com.hsp.billing.service.LateFeeCalculator;
import com.hsp.billing.service.LateFeeCalculator.Money;
import com.hsp.billing.service.LateFeeCalculator.Result;
import com.hsp.billing.service.LateFeeCalculator.Rule;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** F-005 US-11 (AC-11.2 to 11.7, E-9): the late-fee rule of requirements 4.2, without a database. Figures are worked out by hand in the comments. */
class LateFeeCalculatorTest {

    static final LocalDate DUE = LocalDate.of(2026, 12, 16);
    static final BigDecimal CHARGES = new BigDecimal("3837.50");
    static final Rule TWELVE = new Rule(LateFeeMethod.SIMPLE_INTEREST, new BigDecimal("12.00"), null, 0);

    static LocalDate d(int y, int m, int day) {
        return LocalDate.of(y, m, day);
    }

    static BigDecimal bd(String v) {
        return new BigDecimal(v);
    }

    static Result run(LocalDate due, Rule rule, String charges, List<Money> paid, LocalDate on, String already) {
        return LateFeeCalculator.compute(due, rule, bd(charges), paid, on, bd(already));
    }

    @Test
    void firstRunUnpaidCounts15DaysAnd18_92() {
        // 3,837.50 x 15 x 12 / 36,500 = 690,750 / 36,500 = 18.9246 -> 18.92 (AC-11.2)
        Result r = run(DUE, TWELVE, "3837.50", List.of(), d(2027, 1, 1), "0.00");
        assertThat(r.days()).isEqualTo(15);
        assertThat(r.countedTo()).isEqualTo(d(2026, 12, 31));
        assertThat(r.dueSoFar()).isEqualByComparingTo("18.92");
        assertThat(r.amount()).isEqualByComparingTo("18.92");
    }

    @Test
    void nextRunChargesOnlyTheDifference() {
        // 46 days: 3,837.50 x 46 x 12 / 36,500 = 58.0388 -> 58.04; minus 18.92 = 39.12 (AC-11.3)
        Result r = run(DUE, TWELVE, "3837.50", List.of(), d(2027, 2, 1), "18.92");
        assertThat(r.days()).isEqualTo(46);
        assertThat(r.dueSoFar()).isEqualByComparingTo("58.04");
        assertThat(r.amount()).isEqualByComparingTo("39.12");
        assertThat(r.alreadyCharged()).isEqualByComparingTo("18.92");
    }

    @Test
    void partPaymentDuringTheDelaySplitsTheDaysAndRoundsOnce() {
        // 2,000.00 on 24 Dec: 7 days (17-23) on 3,837.50 and 8 days (24-31) on 1,837.50 = 26,862.50 + 14,700.00 = 41,562.50 x 12 / 36,500 = 13.6644 -> 13.66 (AC-11.4)
        Result r = run(DUE, TWELVE, "3837.50", List.of(new Money(d(2026, 12, 24), bd("2000.00"))), d(2027, 1, 1), "0.00");
        assertThat(r.days()).isEqualTo(15);
        assertThat(r.amount()).isEqualByComparingTo("13.66");
    }

    @Test
    void paidInFullLateCountsUpToTheDayBeforeReceipt() {
        // paid on 28 Dec: 11 days (17-27): 3,837.50 x 11 x 12 / 36,500 = 13.8780 -> 13.88 (AC-11.5)
        Result r = run(DUE, TWELVE, "3837.50", List.of(new Money(d(2026, 12, 28), CHARGES)), d(2027, 1, 1), "0.00");
        assertThat(r.days()).isEqualTo(11);
        assertThat(r.countedTo()).isEqualTo(d(2026, 12, 27));
        assertThat(r.amount()).isEqualByComparingTo("13.88");
    }

    @Test
    void paidOnTheDueDateOrBeforeIsOnTime() {
        assertThat(run(DUE, TWELVE, "3837.50", List.of(new Money(DUE, CHARGES)), d(2027, 1, 1), "0.00")).isNull();
        assertThat(run(DUE, TWELVE, "3837.50", List.of(new Money(d(2026, 12, 12), CHARGES)), d(2027, 3, 1), "0.00")).isNull();
        // paid in two parts, both on time
        assertThat(run(DUE, TWELVE, "3837.50", List.of(new Money(d(2026, 12, 1), bd("1000.00")), new Money(DUE, bd("2837.50"))), d(2027, 1, 1), "0.00")).isNull();
    }

    @Test
    void theDueDateItselfAndTheNextDayAreNotLate() {
        assertThat(run(DUE, TWELVE, "3837.50", List.of(), DUE, "0.00")).isNull();
        // the day after the due date: no day to count yet (days up to R - 1 = the due date)
        assertThat(run(DUE, TWELVE, "3837.50", List.of(), DUE.plusDays(1), "0.00")).isNull();
        Result two = run(DUE, TWELVE, "3837.50", List.of(), DUE.plusDays(2), "0.00");
        assertThat(two.days()).isEqualTo(1);
        assertThat(two.amount()).isEqualByComparingTo("1.26"); // 3,837.50 x 12 / 36,500 = 1.2616
    }

    @Test
    void graceDays() {
        Rule grace5 = new Rule(LateFeeMethod.SIMPLE_INTEREST, new BigDecimal("12.00"), null, 5);
        // still unpaid at the end of 21 Dec (16 + 5): interest counts from 17 Dec (AC-11.6)
        Result unpaid = run(DUE, grace5, "3837.50", List.of(), d(2027, 1, 1), "0.00");
        assertThat(unpaid.days()).isEqualTo(15);
        assertThat(unpaid.amount()).isEqualByComparingTo("18.92");
        // paid on 21 Dec, the last grace day: nothing
        assertThat(run(DUE, grace5, "3837.50", List.of(new Money(d(2026, 12, 21), CHARGES)), d(2027, 1, 1), "0.00")).isNull();
        // paid on 22 Dec: late, counted from 17 Dec to 21 Dec = 5 days: 3,837.50 x 5 x 12 / 36,500 = 6.3082 -> 6.31
        Result late = run(DUE, grace5, "3837.50", List.of(new Money(d(2026, 12, 22), CHARGES)), d(2027, 1, 1), "0.00");
        assertThat(late.days()).isEqualTo(5);
        assertThat(late.countedTo()).isEqualTo(d(2026, 12, 21));
        assertThat(late.amount()).isEqualByComparingTo("6.31");
        // a run on the last grace day or the day after it is not yet late / has no day to count
        assertThat(run(DUE, grace5, "3837.50", List.of(), d(2026, 12, 21), "0.00")).isNull();
    }

    @Test
    void fixedAmountIsChargedOnceHoweverLongItStaysUnpaid() {
        Rule fixed = new Rule(LateFeeMethod.FIXED_AMOUNT, null, bd("100.00"), 0);
        Result first = run(DUE, fixed, "3837.50", List.of(), d(2027, 1, 1), "0.00");
        assertThat(first.amount()).isEqualByComparingTo("100.00");
        assertThat(first.days()).isEqualTo(15);
        // second and third run: already charged
        assertThat(run(DUE, fixed, "3837.50", List.of(), d(2027, 2, 1), "100.00")).isNull();
        assertThat(run(DUE, fixed, "3837.50", List.of(), d(2027, 6, 1), "100.00")).isNull();
        // the day after the due date: charged, without days; the bill shows the amount only
        Result next = run(DUE, fixed, "3837.50", List.of(), DUE.plusDays(1), "0.00");
        assertThat(next.amount()).isEqualByComparingTo("100.00");
        assertThat(next.days()).isZero();
        assertThat(next.countedTo()).isEqualTo(DUE);
        // paid on time: nothing; fixed with 5 grace days unpaid at the end of the last grace day
        assertThat(run(DUE, fixed, "3837.50", List.of(new Money(DUE, CHARGES)), d(2027, 1, 1), "0.00")).isNull();
        Rule fixedGrace = new Rule(LateFeeMethod.FIXED_AMOUNT, null, bd("100.00"), 5);
        assertThat(run(DUE, fixedGrace, "3837.50", List.of(new Money(d(2026, 12, 21), CHARGES)), d(2027, 1, 1), "0.00")).isNull();
        assertThat(run(DUE, fixedGrace, "3837.50", List.of(new Money(d(2026, 12, 22), CHARGES)), d(2027, 1, 1), "0.00").amount()).isEqualByComparingTo("100.00");
    }

    @Test
    void roundingIsHalfUpOnTheExactSumAndTinyAmountsStayUncharged() {
        Rule half = new Rule(LateFeeMethod.SIMPLE_INTEREST, new BigDecimal("0.50"), null, 0);
        // 365.00 x 1 day x 0.50 / 36,500 = 0.005 exactly -> 0.01 (half up)
        Result r = run(DUE, half, "365.00", List.of(), DUE.plusDays(2), "0.00");
        assertThat(r.amount()).isEqualByComparingTo("0.01");
        // 364.00 x 1 x 0.50 / 36,500 = 0.00499 -> 0.00: no fee, and the day counts later (E-9)
        assertThat(run(DUE, half, "364.00", List.of(), DUE.plusDays(2), "0.00")).isNull();
        Result later = run(DUE, half, "364.00", List.of(), DUE.plusDays(40), "0.00");
        assertThat(later.days()).isEqualTo(39);
        assertThat(later.dueSoFar()).isEqualByComparingTo("0.19"); // 364 x 39 x 0.5 / 36,500 = 0.1944
    }

    @Test
    void roundingIsDoneOnceOverTheSumNotOverEachStretch() {
        // two stretches of 100.00 x 3 days and 100.00 / 2 stretch... worked as one sum: (200 x 1 + 100 x 1) x 1.00 / 36,500 = 0.0082 -> 0.01, each stretch alone would give 0.00 + 0.00
        Rule one = new Rule(LateFeeMethod.SIMPLE_INTEREST, new BigDecimal("1.00"), null, 0);
        Result r = run(DUE, one, "200.00", List.of(new Money(d(2026, 12, 18), bd("100.00"))), DUE.plusDays(3), "0.00");
        assertThat(r.days()).isEqualTo(2);
        assertThat(r.amount()).isEqualByComparingTo("0.01");
    }

    @Test
    void alwaysDividesBy365AlsoInALeapYear() {
        // due 27 Feb 2028, run 1 Mar 2028: 28 and 29 Feb = 2 days; 10,000.00 x 2 x 12 / 36,500 = 6.5753 -> 6.58
        Result r = run(d(2028, 2, 27), TWELVE, "10000.00", List.of(), d(2028, 3, 1), "0.00");
        assertThat(r.days()).isEqualTo(2);
        assertThat(r.amount()).isEqualByComparingTo("6.58");
    }

    @Test
    void acrossTheFinancialYearBoundary() {
        // due 30 Mar 2027, run 2 Apr 2027: 31 Mar and 1 Apr = 2 days: 10,000.00 x 2 x 12 / 36,500 = 6.58
        Result r = run(d(2027, 3, 30), TWELVE, "10000.00", List.of(), d(2027, 4, 2), "0.00");
        assertThat(r.days()).isEqualTo(2);
        assertThat(r.countedTo()).isEqualTo(d(2027, 4, 1));
        assertThat(r.amount()).isEqualByComparingTo("6.58");
    }

    @Test
    void anOpeningAdvanceCountsFromItsDate() {
        // 1,000.00 of an opening advance received on 30 Nov (before the due date) lowers the unpaid amount for every day
        Result r = run(DUE, TWELVE, "3837.50", List.of(new Money(d(2026, 11, 30), bd("1000.00"))), d(2027, 1, 1), "0.00");
        assertThat(r.amount()).isEqualByComparingTo("13.99"); // 2,837.50 x 15 x 12 / 36,500 = 510,750 / 36,500 = 13.9932
    }
}
