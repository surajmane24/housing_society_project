package com.hsp.common.ops;

import com.hsp.common.ops.OperatorWarnings.Kind;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;

/**
 * When the memory is worth a warning (design 8.2, D-29), one sample a minute. High: above 90 % of the limit in 5 samples in a row, until it was below 85 % for 15 minutes.
 * Rising: the lowest sample of an hour is at least 60 MB above the one 12 hours before, and at least 9 of these 12 hours went up; until the rule does not hold for the 12
 * hours after. The lowest of an hour is what is left after a garbage collection. The first 6 hours after the start do not count: a server fills its caches then.
 * No clock and no input: tests feed it with samples.
 */
final class MemoryTrend {

    /** What a sample changed. A lasting cause begins again once an hour, so that a warning can be repeated after a day. */
    record Event(Kind kind, boolean begins) {}

    static final int HIGH_PERCENT = 90;
    static final int LOW_PERCENT = 85;
    static final int HIGH_SAMPLES = 5;
    static final Duration LOW_FOR = Duration.ofMinutes(15);
    static final Duration WARM_UP = Duration.ofHours(6);
    static final int HOURS = 12;
    static final int HOURS_UP = 9;
    static final long RISE_MB = 60;
    private static final Duration AGAIN = Duration.ofHours(1);

    private final Instant start;
    /** Null: not known, as after a start; a warning of before may still be open. */
    private Boolean high;
    private int above;
    private Instant lowSince;
    private Instant highToldAt;

    /** Null as above. */
    private Boolean rising;
    private int hoursWithoutRise;
    private long hour = -1;
    private long lowest;
    /** The lowest sample of each full hour, the newest last; at most 13. */
    private final Deque<Long> hours = new ArrayDeque<>();

    MemoryTrend(Instant start) {
        this.start = start;
    }

    List<Event> add(Instant at, long usedMb, long limitMb) {
        List<Event> events = new ArrayList<>();
        high(at, usedMb, limitMb, events);
        rising(at, usedMb, events);
        return events;
    }

    private void high(Instant at, long usedMb, long limitMb, List<Event> events) {
        above = usedMb * 100 > limitMb * HIGH_PERCENT ? above + 1 : 0;
        if (above >= HIGH_SAMPLES && (!Boolean.TRUE.equals(high) || !at.isBefore(highToldAt.plus(AGAIN)))) {
            high = true;
            highToldAt = at;
            events.add(new Event(Kind.MEMORY_HIGH, true));
        }
        if (usedMb * 100 >= limitMb * LOW_PERCENT) {
            lowSince = null;
            return;
        }
        if (lowSince == null) {
            lowSince = at;
        }
        if (!Boolean.FALSE.equals(high) && !at.isBefore(lowSince.plus(LOW_FOR))) {
            high = false;
            events.add(new Event(Kind.MEMORY_HIGH, false));
        }
    }

    private void rising(Instant at, long usedMb, List<Event> events) {
        Duration after = Duration.between(start, at).minus(WARM_UP);
        if (after.isNegative()) {
            return;
        }
        long now = after.toHours();
        if (now != hour) {
            if (now == hour + 1 && hour >= 0) {
                hours.addLast(lowest);
                if (hours.size() > HOURS + 1) {
                    hours.removeFirst();
                }
                hourDone(events);
            } else if (hour >= 0) {
                hours.clear(); // the server stood still for an hour or more: nothing to compare
            }
            hour = now;
            lowest = usedMb;
        }
        lowest = Math.min(lowest, usedMb);
    }

    private void hourDone(List<Event> events) {
        if (hours.size() <= HOURS) {
            return;
        }
        int up = 0;
        Iterator<Long> it = hours.iterator();
        long before = it.next();
        while (it.hasNext()) {
            long next = it.next();
            up += next > before ? 1 : 0;
            before = next;
        }
        if (hours.peekLast() - hours.peekFirst() >= RISE_MB && up >= HOURS_UP) {
            rising = true;
            hoursWithoutRise = 0;
            events.add(new Event(Kind.MEMORY_RISING, true));
        } else if (!Boolean.FALSE.equals(rising) && ++hoursWithoutRise >= HOURS) {
            rising = false;
            events.add(new Event(Kind.MEMORY_RISING, false));
        }
    }
}
