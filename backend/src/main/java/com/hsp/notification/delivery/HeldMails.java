package com.hsp.notification.delivery;

import java.time.Duration;
import java.time.Instant;

/** B-091, D-27: how long a message to a former address is kept and tried, counted from the change. */
final class HeldMails {

    /** Its address is kept no longer than this; the same age is fixed in the clean-up function of V38. */
    static final Duration AT_MOST = Duration.ofDays(3);

    private HeldMails() {}

    static boolean over(Instant since, Instant at) {
        return at.isAfter(since.plus(AT_MOST));
    }
}
