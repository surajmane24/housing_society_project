package com.hsp.notification;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.test.context.TestPropertySource;

/**
 * TEST ONLY (slice C): an integration test with the real PUSH Channel ({@code PushChannelSender} + {@code RecordingPushSender}), quiet
 * hours on and the production limit of 10 Normal pushes per hour. All classes with it share one application context. Such a test sets
 * the clock to the hour it needs ({@code PushTest.Clock.at}): its results must not depend on the hour the build runs.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Inherited
@TestPropertySource(properties = {"hsp.notification.push.mode=recording", "hsp.notification.push.quiet-hours-enabled=true",
        "hsp.notification.push.max-per-hour=10"})
public @interface PushTest {

    /** Moves the test clock to today's date in India at the given time (log in again afterwards; reset in {@code @AfterEach}). */
    final class Clock {
        private Clock() {}

        public static void at(com.hsp.common.testsupport.MutableClock clock, java.time.LocalTime time) {
            clock.reset();
            java.time.Instant target = com.hsp.common.time.BusinessTime.today(clock).atTime(time)
                    .atZone(com.hsp.common.time.BusinessTime.ASIA_KOLKATA).toInstant();
            clock.advance(java.time.Duration.between(clock.instant(), target));
        }
    }
}
