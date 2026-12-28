package com.hsp.notification.delivery;

import com.hsp.common.time.BusinessTime;
import com.hsp.notification.api.DeliveryReason;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

/** B-091, D-27: when a message to a former address that found no place of the day is tried again, and when it is given up, counted from the change. Days are days in India. */
final class HeldMails {

    /** Its address is kept no longer than this; the same age is fixed in the clean-up function of V38. */
    static final Duration AT_MOST = Duration.ofDays(3);
    /** A little after midnight, so that a clock that is slightly behind has the new day, too. */
    static final Duration AFTER_MIDNIGHT = Duration.ofMinutes(5);

    private HeldMails() {}

    static boolean noPlace(DeliveryReason skipped) {
        return skipped == DeliveryReason.DAILY_EMAIL_LIMIT || skipped == DeliveryReason.SOCIETY_EMAIL_LIMIT;
    }

    /** 00:05 of the next day. */
    static Instant nextRound(Instant now) {
        return BusinessTime.startOfDay(BusinessTime.today(Clock.fixed(now, ZoneOffset.UTC)).plusDays(1)).plus(AFTER_MIDNIGHT);
    }

    static boolean over(Instant since, Instant at) {
        return at.isAfter(since.plus(AT_MOST));
    }
}
