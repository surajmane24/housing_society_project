package com.hsp.notification.delivery;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

/** BR-11, AC-10.1, trap 10: 22:00 to 07:00 Asia/Kolkata (not UTC, not the server's zone), held until the next 07:00. */
class QuietHoursTest {

    static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    static Instant ist(String localDateTime) {
        return LocalDateTime.parse(localDateTime).atZone(IST).toInstant();
    }

    @Test
    void boundaries() {
        assertThat(QuietHours.contains(ist("2026-12-21T21:59:59"))).isFalse();
        assertThat(QuietHours.contains(ist("2026-12-21T22:00:00"))).isTrue();
        assertThat(QuietHours.contains(ist("2026-12-21T23:59:59"))).isTrue();
        assertThat(QuietHours.contains(ist("2026-12-22T00:00:00"))).isTrue();
        assertThat(QuietHours.contains(ist("2026-12-22T06:59:59.999"))).isTrue();
        assertThat(QuietHours.contains(ist("2026-12-22T07:00:00"))).isFalse();
        assertThat(QuietHours.contains(ist("2026-12-22T12:00:00"))).isFalse();
        // 17:00 UTC is 22:30 in India: quiet, though it is evening in UTC only
        assertThat(QuietHours.contains(Instant.parse("2026-12-21T17:00:00Z"))).isTrue();
        assertThat(QuietHours.contains(Instant.parse("2026-12-21T01:29:59Z"))).isTrue();
        assertThat(QuietHours.contains(Instant.parse("2026-12-21T01:30:00Z"))).isFalse();
    }

    @Test
    void heldUntilTheNextSevenInIndia() {
        assertThat(QuietHours.nextEnd(ist("2026-12-21T22:30:00"))).isEqualTo(ist("2026-12-22T07:00:00"));
        assertThat(QuietHours.nextEnd(ist("2026-12-22T00:10:00"))).isEqualTo(ist("2026-12-22T07:00:00"));
        assertThat(QuietHours.nextEnd(ist("2026-12-31T23:00:00"))).isEqualTo(ist("2027-01-01T07:00:00"));
        assertThat(QuietHours.nextEnd(ist("2026-12-22T06:59:59"))).isEqualTo(ist("2026-12-22T07:00:00"));
    }

    @Test
    void holdUntilOnlyWhenOnAndInside() {
        PushProperties on = new PushProperties(null, null, null, null, null, null, null);
        PushProperties off = new PushProperties(null, null, null, null, null, false, null);
        assertThat(new QuietHours(on).holdUntil(ist("2026-12-21T23:00:00"))).contains(ist("2026-12-22T07:00:00"));
        assertThat(new QuietHours(on).holdUntil(ist("2026-12-21T12:00:00"))).isEmpty();
        assertThat(new QuietHours(off).holdUntil(ist("2026-12-21T23:00:00"))).isEmpty();
        assertThat(on.quietHoursEnabled()).isTrue();
        assertThat(on.maxPerHour()).isEqualTo(10);
    }
}
