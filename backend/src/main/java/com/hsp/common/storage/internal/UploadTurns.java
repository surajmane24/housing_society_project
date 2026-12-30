package com.hsp.common.storage.internal;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.limit.PersonPlaces;
import java.time.Duration;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * One file of a person at a time, on this server (B-063, ADR-017 amendment C.4). {@link ImageCleaner} has two places; without this rule the
 * 60 allowed tries of one person can hold both for minutes, and everybody else gets 503. In memory on purpose: it protects the places of
 * this server. No database call and no transaction in here.
 */
@Component
public class UploadTurns {

    private static final Duration WAIT = Duration.ofSeconds(5);

    private final PersonPlaces turns;

    @Autowired
    public UploadTurns() {
        this(WAIT);
    }

    /** For tests: another waiting time. */
    UploadTurns(Duration wait) {
        this.turns = new PersonPlaces(1, Integer.MAX_VALUE, wait);
    }

    /** @throws HspException 503 when an earlier file of this person is still being worked on after 5 seconds */
    public <T> T oneAtATime(UUID member, Supplier<T> work) {
        try (PersonPlaces.Place turn = turns.take(member)
                .orElseThrow(() -> new HspException(ErrorCode.FILE_STORAGE_UNAVAILABLE, "Another file of the same person is still being worked on"))) {
            return work.get();
        }
    }

    /** For tests: people with a file in work or waiting. */
    int inUse() {
        return turns.callers();
    }
}
