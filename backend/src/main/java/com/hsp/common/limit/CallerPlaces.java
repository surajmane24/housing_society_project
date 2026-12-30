package com.hsp.common.limit;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.limit.PersonPlaces.Place;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * The places of one caller on this server (B-107, B-120, ADR-019): so many ordinary requests, uploads and downloads at the same moment. Without them one person
 * could keep the database connections, or the places for files, of everybody. {@code CallerPlacesFilter} takes a place before the login check, which needs a
 * connection, and gives it back at the end of the request.
 */
@Component
public class CallerPlaces {

    /** What a request does; each kind has places of its own. */
    public enum Kind {
        ORDINARY("requests-at-a-time", 2),
        UPLOAD("file-transfers", 5),
        DOWNLOAD("file-transfers", 5);

        private final String limit;
        private final int retryAfterSeconds;

        Kind(String limit, int retryAfterSeconds) {
            this.limit = limit;
            this.retryAfterSeconds = retryAfterSeconds;
        }
    }

    /** Whose places a request takes: a person, or a network address as its keyed hash for a caller without a login. {@code session} is for the log only. */
    public record Caller(UUID person, UUID session, String addressHash) {

        public static Caller person(UUID person, UUID session) {
            return new Caller(person, session, null);
        }

        public static Caller address(String hash) {
            return new Caller(null, null, hash);
        }

        private Object key() {
            return person != null ? person : addressHash;
        }

        private String logged() {
            return person != null ? "person=" + person + " session=" + session : "address=" + addressHash;
        }
    }

    private static final Logger log = LoggerFactory.getLogger(CallerPlaces.class);
    private static final Duration LOG_PAUSE = Duration.ofMinutes(10);

    private final Map<Kind, PersonPlaces> places = new EnumMap<>(Kind.class);
    /** When the refusal of a caller was logged; older entries go when a new one comes. */
    private final ConcurrentHashMap<Object, Instant> logged = new ConcurrentHashMap<>();
    private final Clock clock;

    public CallerPlaces(CallerPlacesProperties figures, Clock clock) {
        this.clock = clock;
        var ordinary = figures.requestsAtATime();
        places.put(Kind.ORDINARY, new PersonPlaces(ordinary.running(), ordinary.waiting(), ordinary.longestWait()));
        places.put(Kind.UPLOAD, new PersonPlaces(figures.fileTransfers().uploadsAtATime(), 0, Duration.ZERO));
        places.put(Kind.DOWNLOAD, new PersonPlaces(figures.fileTransfers().downloadsAtATime(), 0, Duration.ZERO));
    }

    /** @throws HspException {@code RATE_LIMITED} with {@code limit} and {@code retryAfterSeconds}: this caller has no place left */
    public Place take(Kind kind, Caller caller) {
        return places.get(kind).take(caller.key()).orElseThrow(() -> {
            logOnce(kind, caller);
            return refused(kind.limit, kind.retryAfterSeconds);
        });
    }

    static HspException refused(String limit, int retryAfterSeconds) {
        return new HspException(ErrorCode.RATE_LIMITED, "Limit " + limit + " reached").withDetail("error.RATE_LIMITED." + limit)
                .with("limit", limit).with("retryAfterSeconds", retryAfterSeconds);
    }

    /** Ids only, and once in ten minutes for a caller: whoever sends thousands of requests must not fill the log. */
    private void logOnce(Kind kind, Caller caller) {
        boolean[] first = new boolean[1];
        Instant now = logged.compute(caller.key(), (key, before) -> {
            Instant at = clock.instant(); // in here: a moment read before another thread wrote its own would look like a clock that was set back
            first[0] = before == null || !at.isBefore(before.plus(LOG_PAUSE)) || at.isBefore(before);
            return first[0] ? at : before;
        });
        if (first[0]) {
            logged.values().removeIf(at -> !now.isBefore(at.plus(LOG_PAUSE)));
            log.warn("One caller has too many requests at the same time, the next ones are refused: limit={} {}", kind.limit, caller.logged());
        }
    }

    /** Callers that hold a place or wait for one, over all kinds. */
    public int callers() {
        return places.values().stream().mapToInt(PersonPlaces::callers).sum();
    }

    /** How many requests of this kind the caller has at this moment, at work or waiting. */
    public long inUse(Kind kind, Caller caller) {
        return places.get(kind).inUse(caller.key());
    }
}
