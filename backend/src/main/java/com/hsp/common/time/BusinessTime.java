package com.hsp.common.time;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Time conventions (ADR-005): the JVM, the database session and the {@link Clock} bean work in UTC.
 * Business dates (for example a bill's due date) are interpreted in {@link #ASIA_KOLKATA}.
 * Inject the {@link Clock} instead of calling {@code Instant.now()} so tests can control time.
 */
@Configuration
public class BusinessTime {

    public static final ZoneId ASIA_KOLKATA = ZoneId.of("Asia/Kolkata");

    /** Today's business date in India. Use it for "not in the future" and for dates a person types (never {@code LocalDate.now()}). */
    public static java.time.LocalDate today(Clock clock) {
        return java.time.LocalDate.now(clock.withZone(ASIA_KOLKATA));
    }

    /** The instant this day starts in India. The end of a day is the start of the next one, not included. */
    public static java.time.Instant startOfDay(java.time.LocalDate day) {
        return day.atStartOfDay(ASIA_KOLKATA).toInstant();
    }

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
