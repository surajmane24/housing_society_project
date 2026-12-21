package com.hsp.billing.service;

import com.hsp.billing.entity.LateFeeMethod;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;

/**
 * The late-fee rule of requirements 4.2, as pure code (F-005 BR-14, design 5.4). For one late bill and a run on day R:
 * unpaid charges on a day D = charges - money (on the charges) with a date received on or before D; the fee counts the days from the day
 * after the due date to R - 1 on which something is unpaid; simple interest is rounded ONCE over the exact sum (trap 3), always over 365 days.
 * What was charged before is subtracted by the caller's {@code alreadyCharged}.
 */
public final class LateFeeCalculator {

    private static final BigDecimal DAYS_TIMES_100 = new BigDecimal("36500");

    private LateFeeCalculator() {}

    /** The rule of a late bill (copied onto it when it was made). */
    public record Rule(LateFeeMethod method, BigDecimal rate, BigDecimal amount, int graceDays) {}

    /** Money allocated to the charges of the bill, with the date it was received. */
    public record Money(LocalDate receivedOn, BigDecimal amount) {}

    /**
     * @param days days with something unpaid that were counted (may be 0 for a fixed fee)
     * @param countedTo the last day counted; the due date when no day was counted
     * @param dueSoFar the late fee of this bill up to the day before the run
     * @param amount what is charged now: {@code dueSoFar - alreadyCharged}, always above 0
     */
    public record Result(int days, LocalDate countedTo, BigDecimal dueSoFar, BigDecimal alreadyCharged, BigDecimal amount) {}

    /** Unpaid charges at the end of day {@code day}. */
    public static BigDecimal unpaidOn(BigDecimal charges, List<Money> paid, LocalDate day) {
        BigDecimal sum = BigDecimal.ZERO;
        for (Money m : paid) {
            if (!m.receivedOn().isAfter(day)) {
                sum = sum.add(m.amount());
            }
        }
        return charges.subtract(sum);
    }

    /** The last day of grace: due date plus grace days. */
    public static LocalDate lastGraceDay(LocalDate dueDate, int graceDays) {
        return dueDate.plusDays(graceDays);
    }

    /**
     * @return what to charge now for this bill, or null when it is not late, nothing is unpaid at the end of the last grace day, or the
     *         fee so far is not more than what was charged already
     */
    public static Result compute(LocalDate dueDate, Rule rule, BigDecimal charges, List<Money> paid, LocalDate run, BigDecimal alreadyCharged) {
        LocalDate lastGrace = lastGraceDay(dueDate, rule.graceDays());
        if (!run.isAfter(lastGrace) || unpaidOn(charges, paid, lastGrace).signum() <= 0) {
            return null;
        }
        List<Money> byDate = paid.stream().sorted(Comparator.comparing(Money::receivedOn)).toList();
        LocalDate end = run.minusDays(1);
        LocalDate day = dueDate.plusDays(1);
        BigDecimal sum = BigDecimal.ZERO;
        int days = 0;
        LocalDate countedTo = dueDate;
        while (!day.isAfter(end)) {
            LocalDate next = null;
            BigDecimal received = BigDecimal.ZERO;
            for (Money m : byDate) {
                if (!m.receivedOn().isAfter(day)) {
                    received = received.add(m.amount());
                } else if (next == null) {
                    next = m.receivedOn();
                }
            }
            LocalDate segmentEnd = next == null || next.minusDays(1).isAfter(end) ? end : next.minusDays(1);
            long length = ChronoUnit.DAYS.between(day, segmentEnd) + 1;
            BigDecimal unpaid = charges.subtract(received);
            if (unpaid.signum() > 0) {
                sum = sum.add(unpaid.multiply(BigDecimal.valueOf(length)));
                days += (int) length;
                countedTo = segmentEnd;
            }
            day = segmentEnd.plusDays(1);
        }
        BigDecimal dueSoFar = rule.method() == LateFeeMethod.SIMPLE_INTEREST ? sum.multiply(rule.rate()).divide(DAYS_TIMES_100, 2, RoundingMode.HALF_UP)
                : rule.amount().setScale(2, RoundingMode.UNNECESSARY);
        BigDecimal now = dueSoFar.subtract(alreadyCharged);
        return now.signum() <= 0 ? null : new Result(days, countedTo, dueSoFar, alreadyCharged, now);
    }
}
