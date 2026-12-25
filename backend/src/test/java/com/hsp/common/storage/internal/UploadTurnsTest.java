package com.hsp.common.storage.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** B-063 (ADR-017 amendment C.4): one file of a person at a time, and nobody is kept out for good. */
class UploadTurnsTest {

    private final ExecutorService pool = Executors.newCachedThreadPool();
    private final UUID person = UUID.randomUUID();

    @AfterEach
    void stop() {
        pool.shutdownNow();
    }

    /** Somebody works on a file of {@code who} until the latch opens. */
    private Future<String> busy(UploadTurns turns, UUID who, CountDownLatch end) throws InterruptedException {
        CountDownLatch started = new CountDownLatch(1);
        Future<String> work = pool.submit(() -> turns.oneAtATime(who, () -> {
            started.countDown();
            await(end);
            return "first";
        }));
        assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
        return work;
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void isBusy(Throwable e) {
        assertThat(e).isInstanceOfSatisfying(HspException.class, x -> assertThat(x.code()).isEqualTo(ErrorCode.FILE_STORAGE_UNAVAILABLE));
    }

    @Test
    void theSecondFileWaitsForTheFirst() throws Exception {
        UploadTurns turns = new UploadTurns(Duration.ofSeconds(10));
        CountDownLatch end = new CountDownLatch(1);
        Future<String> first = busy(turns, person, end);
        AtomicInteger ran = new AtomicInteger();
        Future<Integer> second = pool.submit(() -> turns.oneAtATime(person, ran::incrementAndGet));
        Thread.sleep(200);
        assertThat(ran).hasValue(0);
        end.countDown();
        assertThat(second.get(5, TimeUnit.SECONDS)).isEqualTo(1);
        assertThat(first.get()).isEqualTo("first");
        assertThat(turns.inUse()).isZero();
    }

    @Test
    void whoWaitsTooLongIsToldThatItIsBusyAndTheNextTryWorks() throws Exception {
        UploadTurns turns = new UploadTurns(Duration.ofMillis(100));
        CountDownLatch end = new CountDownLatch(1);
        Future<String> first = busy(turns, person, end);
        assertThatThrownBy(() -> turns.oneAtATime(person, () -> "second")).satisfies(UploadTurnsTest::isBusy);
        assertThat(turns.inUse()).as("the first is still at work").isEqualTo(1);
        end.countDown();
        first.get(5, TimeUnit.SECONDS);
        assertThat(turns.inUse()).isZero();
        assertThat(turns.oneAtATime(person, () -> "third")).isEqualTo("third");
    }

    @Test
    void anotherPersonNeverWaits() throws Exception {
        UploadTurns turns = new UploadTurns(Duration.ofMillis(100));
        CountDownLatch end = new CountDownLatch(1);
        busy(turns, person, end);
        assertThat(turns.oneAtATime(UUID.randomUUID(), () -> "other")).isEqualTo("other");
        end.countDown();
    }

    @Test
    void anErrorOfAnyKindGivesTheTurnBack() {
        UploadTurns turns = new UploadTurns(Duration.ofMillis(100));
        for (Throwable t : List.of(new IllegalStateException("refused"), new OutOfMemoryError("test"), new StackOverflowError())) {
            assertThatThrownBy(() -> turns.oneAtATime(person, () -> {
                throw UploadTurnsTest.<RuntimeException>sneaky(t);
            })).isSameAs(t);
            assertThat(turns.inUse()).isZero();
        }
        assertThat(turns.oneAtATime(person, () -> "next")).isEqualTo("next");
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> T sneaky(Throwable t) throws T {
        throw (T) t;
    }

    @Test
    void aWaitingRequestThatIsStoppedLeavesNothingBehind() throws Exception {
        UploadTurns turns = new UploadTurns(Duration.ofSeconds(30));
        CountDownLatch end = new CountDownLatch(1);
        Future<String> first = busy(turns, person, end);
        Throwable[] seen = new Throwable[1];
        boolean[] interrupted = new boolean[1];
        Thread waiting = new Thread(() -> {
            try {
                turns.oneAtATime(person, () -> "never");
            } catch (RuntimeException e) {
                seen[0] = e;
                interrupted[0] = Thread.currentThread().isInterrupted();
            }
        });
        waiting.start();
        waiting.interrupt();
        waiting.join(5_000);
        isBusy(seen[0]);
        assertThat(interrupted[0]).isTrue();
        end.countDown();
        first.get(5, TimeUnit.SECONDS);
        assertThat(turns.inUse()).isZero();
    }

    /** Many people, many requests, every third one fails: never two files of one person together, and the map is empty at the end. */
    @Test
    void underLoadThereIsOneFileOfAPersonAndNoLeak() throws Exception {
        UploadTurns turns = new UploadTurns(Duration.ofSeconds(30));
        List<UUID> people = java.util.stream.Stream.generate(UUID::randomUUID).limit(5).toList();
        List<AtomicInteger> working = people.stream().map(p -> new AtomicInteger()).toList();
        AtomicInteger together = new AtomicInteger();
        AtomicInteger done = new AtomicInteger();
        List<Future<?>> all = new ArrayList<>();
        for (int i = 0; i < 2_000; i++) {
            int n = i;
            all.add(pool.submit(() -> {
                try {
                    turns.oneAtATime(people.get(n % 5), () -> {
                        if (working.get(n % 5).incrementAndGet() > 1) {
                            together.incrementAndGet();
                        }
                        Thread.yield();
                        working.get(n % 5).decrementAndGet();
                        done.incrementAndGet();
                        if (n % 3 == 0) {
                            throw new IllegalStateException("refused");
                        }
                        return n;
                    });
                } catch (IllegalStateException e) {
                    // as a refused picture
                }
            }));
        }
        for (Future<?> f : all) {
            f.get(60, TimeUnit.SECONDS);
        }
        assertThat(done).hasValue(2_000);
        assertThat(together).hasValue(0);
        assertThat(turns.inUse()).isZero();
    }
}
