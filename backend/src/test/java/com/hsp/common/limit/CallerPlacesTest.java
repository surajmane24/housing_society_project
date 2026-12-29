package com.hsp.common.limit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** B-120: what a caller is told, and that the kinds do not share places. */
class CallerPlacesTest {

    private final CallerPlaces places = new CallerPlaces(new CallerPlacesProperties(new RequestsAtATime(1, 1, Duration.ofMillis(20)), new FileTransfers(1, 1), new SocietyWaits(1)),
            Clock.systemUTC());
    private final Caller person = Caller.person(UUID.randomUUID(), UUID.randomUUID());

    private void refused(Kind kind, Caller caller, String limit, int seconds) {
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
}
