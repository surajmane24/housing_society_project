package com.hsp.common.limit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.limit.CallerPlaces.Caller;
import com.hsp.common.limit.CallerPlaces.Kind;
import com.hsp.common.limit.CallerPlacesProperties.FileTransfers;
import com.hsp.common.limit.CallerPlacesProperties.RequestsAtATime;
import com.hsp.common.limit.CallerPlacesProperties.SocietyWaits;
import com.hsp.common.limit.PersonPlaces.Place;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** B-120: what a caller is told, and that the kinds do not share places. */
@ExtendWith(OutputCaptureExtension.class)
class CallerPlacesTest {

    private static final CallerPlacesProperties FIGURES =
            new CallerPlacesProperties(new RequestsAtATime(1, 1, Duration.ofMillis(20)), new FileTransfers(1, 1), new SocietyWaits(1));
    private static final Instant NOW = Instant.parse("2026-12-29T10:00:00Z");

    private final CallerPlaces places = new CallerPlaces(FIGURES, Clock.systemUTC());
    private final Caller person = Caller.person(UUID.randomUUID(), UUID.randomUUID());

    private void refused(Kind kind, Caller caller, String limit, int seconds) {
        refused(places, kind, caller, limit, seconds);
    }

    private static void refused(CallerPlaces places, Kind kind, Caller caller, String limit, int seconds) {
        assertThatThrownBy(() -> places.take(kind, caller)).isInstanceOfSatisfying(HspException.class, e -> {
            assertThat(e.code()).isEqualTo(ErrorCode.RATE_LIMITED);
            assertThat(e.detailKey()).isEqualTo("error.RATE_LIMITED." + limit);
            assertThat(e.properties()).containsEntry("limit", limit).containsEntry("retryAfterSeconds", seconds);
        });
    }

    /** AC-B120.3: whoever waited longer than the set time gets the same answer as the one too many. */
    @Test
    void aWaitThatRanOutIsAnsweredLikeTheOneTooMany() {
        try (Place first = places.take(Kind.ORDINARY, person)) {
            refused(Kind.ORDINARY, person, "requests-at-a-time", 2);
            assertThat(places.inUse(Kind.ORDINARY, person)).isEqualTo(1);
        }
        places.take(Kind.ORDINARY, person).close();
        assertThat(places.callers()).isZero();
    }

    @Test
    void eachKindAndEachCallerHasItsOwnPlaces() {
        for (Kind kind : Kind.values()) {
            places.take(kind, person);
        }
        refused(Kind.UPLOAD, person, "file-transfers", 5);
        refused(Kind.DOWNLOAD, person, "file-transfers", 5);
        refused(Kind.UPLOAD, Caller.person(person.person(), UUID.randomUUID()), "file-transfers", 5); // another session of the same person
        places.take(Kind.UPLOAD, Caller.person(UUID.randomUUID(), person.session())).close();
        places.take(Kind.ORDINARY, Caller.address("0a1b")).close();
        assertThat(places.callers()).isEqualTo(3);
    }

    /** AC-B120.8: refusals at the same moment write one line together. One of them reads the time and goes on only after the next one is through. */
    @Test
    void refusalsAtTheSameMomentAreOneLineInTheLog(CapturedOutput log) throws Exception {
        var secondIsThrough = new CountDownLatch(1);
        var firstHasRead = new CountDownLatch(1);
        Clock clock = mock(Clock.class);
        when(clock.instant()).thenAnswer(first -> {
            firstHasRead.countDown();
            secondIsThrough.await(1, TimeUnit.SECONDS);
            return NOW;
        }).thenReturn(NOW.plusMillis(1));
        CallerPlaces two = new CallerPlaces(FIGURES, clock);
        two.take(Kind.UPLOAD, person);
        try (var threads = Executors.newFixedThreadPool(1)) {
            var first = threads.submit(() -> refused(two, Kind.UPLOAD, person, "file-transfers", 5));
            firstHasRead.await();
            refused(two, Kind.UPLOAD, person, "file-transfers", 5);
            secondIsThrough.countDown();
            first.get();
        }
        assertThat(log.getAll().lines().filter(l -> l.contains("person=" + person.person()))).hasSize(1);
    }
}
