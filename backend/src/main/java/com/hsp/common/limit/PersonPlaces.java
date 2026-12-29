package com.hsp.common.limit;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * A few places at the same moment for each caller, on this server (B-107, B-120, ADR-019). So many of a caller are at work, so many more wait in the order they came,
 * and the next one gets nothing at once. In memory on purpose: it protects what this server has, and whoever waits holds no database connection. For "so many times
 * in an hour" there is {@link ActionLimiter}.
 *
 * <p>The caller is any key with {@code equals}: the id of a person, of a society, the hash of a network address.
 */
public final class PersonPlaces {

    /** A place that was taken. {@link #close} gives it back; a second call does nothing, and any thread may do it. */
    public interface Place extends AutoCloseable {

        @Override
        void close();
    }

    /** {@code users}: who is at work or waits; changed only inside {@code compute}, so an entry in use is never removed. */
    private static final class Caller {
        final Semaphore places;
        long users;

        Caller(int atWork) {
            places = new Semaphore(atWork, true);
        }
    }

    private final ConcurrentHashMap<Object, Caller> callers = new ConcurrentHashMap<>();
    private final int atWork;
    private final long most;
    private final Duration wait;

    /**
     * @param atWork  places of one caller
     * @param waiting so many more may wait; 0: nobody waits
     * @param wait    the longest time to wait
     */
    public PersonPlaces(int atWork, int waiting, Duration wait) {
        if (atWork < 1 || waiting < 0 || wait.isNegative()) {
            throw new IllegalArgumentException("At least one place, and no negative waiting");
        }
        this.atWork = atWork;
        this.most = (long) atWork + waiting;
        this.wait = wait;
    }

    /** A place for this caller, at once or after waiting for it. Empty: too many already wait, or the time ran out. */
    public Optional<Place> take(Object key) {
        boolean[] in = new boolean[1];
        Caller caller = callers.compute(key, (k, c) -> {
            Caller mine = c == null ? new Caller(atWork) : c;
            if (mine.users < most) {
                mine.users++;
                in[0] = true;
            }
            return mine;
        });
        if (!in[0]) {
            return Optional.empty();
        }
        boolean mine = false;
        try {
            mine = caller.places.tryAcquire(wait.toNanos(), TimeUnit.NANOSECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            if (!mine) {
                leave(key);
            }
        }
        if (!mine) {
            return Optional.empty();
        }
        AtomicBoolean open = new AtomicBoolean(true);
        return Optional.of(() -> {
            if (open.getAndSet(false)) {
                caller.places.release();
                leave(key);
            }
        });
    }

    private void leave(Object key) {
        callers.computeIfPresent(key, (k, c) -> --c.users == 0 ? null : c);
    }

    /** Callers with a place or waiting for one. */
    public int callers() {
        return callers.size();
    }

    /** How many of this caller are at work or wait. */
    public long inUse(Object key) {
        long[] users = new long[1];
        callers.computeIfPresent(key, (k, c) -> {
            users[0] = c.users;
            return c;
        });
        return users[0];
    }
}
