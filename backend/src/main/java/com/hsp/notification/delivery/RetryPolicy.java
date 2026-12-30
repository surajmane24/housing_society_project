package com.hsp.notification.delivery;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * AC-8.2: after a temporary failure the Delivery is tried again after 1, 5 and 30 minutes; after the 4th attempt it is Failed. A message to a former mailbox
 * (a Delivery with a stored address) is tried for 3 days from the change instead (B-114, D-42): 9 times at most, the last one about 69 hours after the first.
 */
public final class RetryPolicy {

    public static final int MAX_ATTEMPTS = 4;
    static final List<Duration> WAITS = List.of(Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(30));
    /** With the first try 9 in all; {@code ck_delivery_attempts} allows 10. */
    static final List<Duration> WAITS_OF_HELD = List.of(Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(30), Duration.ofHours(2), Duration.ofHours(6),
            Duration.ofHours(12), Duration.ofHours(24), Duration.ofHours(24));

    private RetryPolicy() {}

    /** When to try again after attempt number {@code attempt} (1-based) failed for a passing reason; empty = no try left. */
    public static Optional<Instant> retryAt(int attempt, Instant now) {
        if (attempt < 1 || attempt >= MAX_ATTEMPTS) {
            return Optional.empty();
        }
        return Optional.of(now.plus(WAITS.get(attempt - 1)));
    }

    /** The same for a message to a former mailbox that was asked for at {@code since}: never a try after it is 3 days old. */
    public static Optional<Instant> retryHeldAt(int attempt, Instant now, Instant since) {
        if (attempt < 1 || attempt > WAITS_OF_HELD.size()) {
            return Optional.empty();
        }
        return Optional.of(now.plus(WAITS_OF_HELD.get(attempt - 1))).filter(next -> !HeldMails.over(since, next));
    }
}
