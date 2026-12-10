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

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
