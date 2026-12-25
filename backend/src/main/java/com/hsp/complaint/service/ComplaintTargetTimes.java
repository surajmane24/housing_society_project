package com.hsp.complaint.service;

import com.hsp.common.time.BusinessTime;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;

/** The clock of the target times (US-13), always in India whatever the zone of the server. How many hours or days: {@link ComplaintTargets}. */
public final class ComplaintTargetTimes {

    private static final LocalTime OPENS = LocalTime.of(8, 0);
    private static final LocalTime CLOSES = LocalTime.of(20, 0);
    private static final LocalTime REMINDER = LocalTime.of(10, 0);

    private ComplaintTargetTimes() {}

    /** The moment after this many hours of the helpdesk, which is open every day from 08:00 to 20:00 (AC-13.2), in whole seconds as every target (the key of a reminder names it). */
    public static Instant answerBy(Instant start, int helpdeskHours) {
        ZonedDateTime at = start.atZone(BusinessTime.ASIA_KOLKATA);
        if (at.toLocalTime().isBefore(OPENS)) {
            at = at.with(OPENS);
        }
        Duration left = Duration.ofHours(helpdeskHours);
        while (true) {
            ZonedDateTime closing = at.with(CLOSES);
            if (at.isBefore(closing) && !at.plus(left).isAfter(closing)) {
                return at.plus(left).truncatedTo(ChronoUnit.SECONDS).toInstant();
            }
            if (at.isBefore(closing)) {
                left = left.minus(Duration.between(at, closing));
            }
            at = at.plusDays(1).with(OPENS);
        }
    }

    /** 20:00 on the Nth day after the day of {@code start} (AC-13.3). */
    public static Instant solveBy(Instant start, int days) {
        return start.atZone(BusinessTime.ASIA_KOLKATA).plusDays(days).with(CLOSES).toInstant();
    }

    /** 10:00 on the day before "Solve by" (AC-13.9). */
    public static Instant dueTomorrowAt(Instant solveBy) {
        return solveBy.atZone(BusinessTime.ASIA_KOLKATA).minusDays(1).with(REMINDER).toInstant();
    }

    /** The same rule from the other side, for a query: {@link #dueTomorrowAt} has come for every "Solve by" before this moment, and for no later one. */
    public static Instant dueTomorrowBefore(Instant now) {
        ZonedDateTime at = now.atZone(BusinessTime.ASIA_KOLKATA);
        return at.toLocalDate().plusDays(at.toLocalTime().isBefore(REMINDER) ? 1 : 2).atStartOfDay(BusinessTime.ASIA_KOLKATA).toInstant();
    }
}
