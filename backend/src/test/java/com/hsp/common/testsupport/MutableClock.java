package com.hsp.common.testsupport;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

/** The application Clock in tests: real time plus an offset the test can advance (audit timestamps). */
public class MutableClock extends Clock {

    private volatile Duration offset = Duration.ZERO;

    public void advance(Duration d) {
        offset = offset.plus(d);
    }

    public void reset() {
        offset = Duration.ZERO;
    }

    /**
     * F-005 trap 17: moves the clock to a given business day, at noon in India (so the day cannot flip to the day before or after in UTC).
     * A test that does this must log in again afterwards (tokens and sessions are made by this clock) and call {@link #reset()} in
     * {@code @AfterEach}, because the clock is shared by every test of the same application context.
     */
    public void setToday(java.time.LocalDate day) {
        offset = Duration.between(Instant.now(), day.atTime(12, 0).atZone(ZoneId.of("Asia/Kolkata")).toInstant());
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    /** Same time and offset, in the asked zone, as the real clock does (F-003/BUG-13: so {@code BusinessTime.today} is the India date). */
    @Override
    public Clock withZone(ZoneId zone) {
        return new Zoned(this, zone);
    }

    @Override
    public Instant instant() {
        return Instant.now().plus(offset);
    }

    private static final class Zoned extends Clock {
        private final Clock base;
        private final ZoneId zone;

        Zoned(Clock base, ZoneId zone) {
            this.base = base;
            this.zone = zone;
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId other) {
            return new Zoned(base, other);
        }

        @Override
        public Instant instant() {
            return base.instant();
        }
    }
}
