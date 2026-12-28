package com.hsp.notification.delivery;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The two lists of pauses: four tries for every message, 3 days for the one to a former mailbox (AC-8.2, B-114). */
class RetryPolicyTest {

    private static final Instant NOW = Instant.parse("2027-05-10T06:30:00Z");

    @Test
    void everyOtherMessageHasFourTries() {
        assertThat(RetryPolicy.retryAt(1, NOW)).contains(NOW.plus(Duration.ofMinutes(1)));
        assertThat(RetryPolicy.retryAt(2, NOW)).contains(NOW.plus(Duration.ofMinutes(5)));
        assertThat(RetryPolicy.retryAt(3, NOW)).contains(NOW.plus(Duration.ofMinutes(30)));
        for (int attempt : new int[] {4, 5, 9}) {
            assertThat(RetryPolicy.retryAt(attempt, NOW)).as("after try " + attempt).isEmpty();
        }
    }

    /** AC-B114.2: nine tries, the last one about 69 hours after the first; {@code ck_delivery_attempts} allows ten. */
    @Test
    void aMessageToAFormerMailboxIsTriedForThreeDays() {
        List<Duration> after = new ArrayList<>();
        Instant at = NOW;
        int tries = 1;
        for (Optional<Instant> next; (next = RetryPolicy.retryHeldAt(tries, at, NOW)).isPresent(); tries++) {
            after.add(Duration.between(at, next.get()));
            at = next.get();
        }
        assertThat(after).containsExactly(Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(30), Duration.ofHours(2), Duration.ofHours(6), Duration.ofHours(12),
                Duration.ofHours(24), Duration.ofHours(24));
        assertThat(tries).isEqualTo(9);
        assertThat(Duration.between(NOW, at)).isEqualTo(Duration.ofHours(68).plusMinutes(36));
    }

    /** The border counts from the change, not from the first try: a message whose place was one of a later day has fewer tries. */
    @ParameterizedTest
    @ValueSource(ints = {1, 4, 8})
    void noTryIsMadeWhenTheChangeIsThreeDaysOld(int attempt) {
        Duration pause = RetryPolicy.WAITS_OF_HELD.get(attempt - 1);
        Instant lastMoment = NOW.plus(Duration.ofDays(3)).minus(pause);
        assertThat(RetryPolicy.retryHeldAt(attempt, lastMoment.minusSeconds(1), NOW)).contains(NOW.plus(Duration.ofDays(3)).minusSeconds(1));
        assertThat(RetryPolicy.retryHeldAt(attempt, lastMoment.plusSeconds(1), NOW)).isEmpty();
    }
}
