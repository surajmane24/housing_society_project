package com.hsp.common.storage.internal;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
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

    /** {@code users}: who holds the turn or waits for it; changed only inside {@code compute}, so an entry in use is never removed. */
    private static final class Turn {
        final Semaphore place = new Semaphore(1, true);
        int users;
    }

    private final ConcurrentHashMap<UUID, Turn> turns = new ConcurrentHashMap<>();
    private final Duration wait;

    @Autowired
    public UploadTurns() {
        this(WAIT);
    }

    /** For tests: another waiting time. */
    UploadTurns(Duration wait) {
        this.wait = wait;
    }

    /** @throws HspException 503 when an earlier file of this person is still being worked on after 5 seconds */
    public <T> T oneAtATime(UUID member, Supplier<T> work) {
        Turn turn = turns.compute(member, (id, t) -> {
            Turn mine = t == null ? new Turn() : t;
            mine.users++;
            return mine;
        });
        try {
            if (!takeTurn(turn)) {
                throw new HspException(ErrorCode.FILE_STORAGE_UNAVAILABLE, "Another file of the same person is still being worked on");
            }
            try {
                return work.get();
            } finally {
                turn.place.release();
            }
        } finally {
            turns.compute(member, (id, t) -> --turn.users == 0 ? null : t);
        }
    }

    private boolean takeTurn(Turn turn) {
        try {
            return turn.place.tryAcquire(wait.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /** For tests: people with a file in work or waiting. */
    int inUse() {
        return turns.size();
    }
}
