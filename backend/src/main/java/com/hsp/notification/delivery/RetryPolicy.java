package com.hsp.notification.delivery;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** AC-8.2: after a temporary failure the Delivery is tried again after 1, 5 and 30 minutes; after the 4th attempt it is Failed. */
public final class RetryPolicy {

    public static final int MAX_ATTEMPTS = 4;
    static final List<Duration> WAITS = List.of(Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(30));

    private RetryPolicy() {}

    /** When to try again after attempt number {@code attempt} (1-based) failed for a passing reason; empty = no try left. */
    public static Optional<Instant> retryAt(int attempt, Instant now) {
        if (attempt < 1 || attempt >= MAX_ATTEMPTS) {
            return Optional.empty();
        }
        return Optional.of(now.plus(WAITS.get(attempt - 1)));
    }
}
