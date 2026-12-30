package com.hsp.common.testsupport;

import com.hsp.common.storage.internal.ObjectStore;
import com.hsp.common.storage.internal.ObjectStoreException;
import com.hsp.common.storage.internal.S3ObjectStore;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * TEST ONLY. The real store of {@link TestStorage}, which a test can break: {@link #failOn} makes calls fail as if the storage was down,
 * {@link #loseAnswerOfPut} stores the bytes and then fails. Every call also proves that no database transaction is open (design 9.4, trap 4).
 * Call {@link #repair()} in {@code @AfterEach}.
 */
@Component
@Primary
public class FaultyObjectStore implements ObjectStore {

    public enum Call { PUT, GET, DELETE, EXISTS }

    private final S3ObjectStore real;
    private final Set<Call> broken = ConcurrentHashMap.newKeySet();
    private final AtomicInteger calls = new AtomicInteger();
    private volatile boolean loseAnswerOfPut;
    private volatile boolean deleteDoesNothing;
    private volatile String brokenKeyPart;
    private volatile CountDownLatch held;

    public FaultyObjectStore(S3ObjectStore real) {
        this.real = real;
    }

    public void failOn(Call... calls) {
        broken.addAll(Set.of(calls));
    }

    /** Every call for a key with this text in it fails, for example one society. */
    public void failForKeysWith(String part) {
        brokenKeyPart = part;
    }

    public void loseAnswerOfPut() {
        loseAnswerOfPut = true;
    }

    /** The storage says "deleted" and keeps the object. */
    public void deleteDoesNothing() {
        deleteDoesNothing = true;
    }

    /** Every GET waits until {@link #repair()}, at most a minute: a slow storage. */
    public void holdGets() {
        held = new CountDownLatch(1);
    }

    public void repair() {
        CountDownLatch waiting = held;
        held = null;
        if (waiting != null) {
            waiting.countDown();
        }
        broken.clear();
        loseAnswerOfPut = false;
        deleteDoesNothing = false;
        brokenKeyPart = null;
        calls.set(0);
    }

    /** Calls since the last {@link #repair()}. */
    public int calls() {
        return calls.get();
    }

    private void before(Call call, String key) {
        calls.incrementAndGet();
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new AssertionError("The storage was called inside a database transaction");
        }
        if (broken.contains(call) || brokenKeyPart != null && key.contains(brokenKeyPart)) {
            throw new ObjectStoreException("broken by the test");
        }
    }

    @Override
    public void put(String key, byte[] bytes, String contentType) {
        before(Call.PUT, key);
        real.put(key, bytes, contentType);
        if (loseAnswerOfPut) {
            throw new ObjectStoreException("the answer got lost");
        }
    }

    @Override
    public Optional<byte[]> get(String key) {
        before(Call.GET, key);
        CountDownLatch waiting = held;
        if (waiting != null) {
            try {
                waiting.await(1, TimeUnit.MINUTES);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        return real.get(key);
    }

    @Override
    public void delete(String key) {
        before(Call.DELETE, key);
        if (!deleteDoesNothing) {
            real.delete(key);
        }
    }

    @Override
    public boolean exists(String key) {
        before(Call.EXISTS, key);
        return real.exists(key);
    }
}
