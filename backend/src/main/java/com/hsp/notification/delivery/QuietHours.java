package com.hsp.notification.delivery;

import com.hsp.common.time.BusinessTime;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Quiet hours (BR-11, US-10, design 5.4, trap 10): 22:00 to 07:00 Asia/Kolkata. A Normal push made in this time is {@code HELD} until
 * the next 07:00; Urgent pushes, the inbox and e-mail are never held. Callers pass the injected {@code Clock}'s time, so tests move
 * the clock. {@code hsp.notification.push.quiet-hours-enabled=false} switches them off for tests that do not test them (their
 * results must not depend on the hour the build runs); a staging or production server refuses to start with it
 * ({@link PushChannelGuard}).
 */
@Component
public class QuietHours {

    public static final LocalTime START = LocalTime.of(22, 0);
    public static final LocalTime END = LocalTime.of(7, 0);

    private final boolean enabled;

    public QuietHours(PushProperties properties) {
        this.enabled = properties.quietHoursEnabled();
    }

    /** The end of the hold for a Normal push that would go out at {@code at}; empty outside quiet hours. */
    public Optional<Instant> holdUntil(Instant at) {
        return enabled && contains(at) ? Optional.of(nextEnd(at)) : Optional.empty();
    }

    /** True from 22:00:00 (inclusive) to 07:00:00 (exclusive) India time. */
    public static boolean contains(Instant at) {
        LocalTime t = at.atZone(BusinessTime.ASIA_KOLKATA).toLocalTime();
        return !t.isBefore(START) || t.isBefore(END);
    }

    /** The next 07:00 India time after {@code at} (the same morning before 07:00, else the next morning). */
    public static Instant nextEnd(Instant at) {
        ZonedDateTime local = at.atZone(BusinessTime.ASIA_KOLKATA);
        ZonedDateTime end = local.toLocalDate().atTime(END).atZone(BusinessTime.ASIA_KOLKATA);
        return (local.isBefore(end) ? end : end.plusDays(1)).toInstant();
    }
}
