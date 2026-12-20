package com.hsp.common.testsupport;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.time.BusinessTime;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

/** F-003/BUG-13: the test clock keeps the zone it is asked for, so the business date in tests is the India date, as in production. */
class MutableClockTest {

    @Test
    void theBusinessDateIsTheIndiaDateAfterTwentyHoursUtc() {
        MutableClock clock = new MutableClock();
        // 20:10 UTC on a day ahead is 01:40 IST on the NEXT day (a few milliseconds of drift do not matter)
        LocalDate utcDay = LocalDate.now(ZoneOffset.UTC).plusDays(1);
        Instant target = utcDay.atTime(20, 10).toInstant(ZoneOffset.UTC);
        clock.advance(Duration.between(Instant.now(), target));

        assertThat(LocalDate.now(clock)).isEqualTo(utcDay);
        assertThat(BusinessTime.today(clock)).isEqualTo(utcDay.plusDays(1));
        assertThat(clock.withZone(BusinessTime.ASIA_KOLKATA).getZone()).isEqualTo(BusinessTime.ASIA_KOLKATA);
        assertThat(clock.getZone()).isEqualTo(ZoneOffset.UTC);
    }

    @Test
    void theZonedViewFollowsTheOffsetOfTheClock() {
        MutableClock clock = new MutableClock();
        var india = clock.withZone(BusinessTime.ASIA_KOLKATA);
        clock.advance(Duration.ofDays(2));
        assertThat(india.instant()).isAfter(Instant.now().plus(Duration.ofDays(1)));
    }

    @Test
    void setTodayGivesTheBusinessDayAtNoonInIndia() {
        MutableClock clock = new MutableClock();
        for (LocalDate day : new LocalDate[] {LocalDate.of(2027, 3, 31), LocalDate.of(2027, 4, 1), LocalDate.of(2028, 2, 29), LocalDate.of(2026, 12, 16)}) {
            clock.setToday(day);
            assertThat(BusinessTime.today(clock)).isEqualTo(day);
        }
        clock.reset();
        assertThat(BusinessTime.today(clock)).isEqualTo(BusinessTime.today(new MutableClock()));
    }
}
