package com.hsp.common.limit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.limit.PersonPlaces.Place;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** B-107, B-120: a few places at the same moment for each caller, and a waiting room. Nothing here depends on the speed of the computer: a wait is long, or 0. */
class PersonPlacesTest {

    private static final Duration LONG = Duration.ofMinutes(5);

    private final ExecutorService threads = Executors.newCachedThreadPool();
    private final UUID person = UUID.randomUUID();

    @AfterEach
    void stop() {
        threads.shutdownNow();
    }

    private static void untilInUse(PersonPlaces places, Object key, long n) throws InterruptedException {
        for (int i = 0; places.inUse(key) != n; i++) {
            assertThat(i).as("still %d in use", places.inUse(key)).isLessThan(3000);
            Thread.sleep(10);
        }
    }

    @Test
    void withoutAWaitingRoomTheNextOneGetsNothingAtOnce() {
        PersonPlaces places = new PersonPlaces(3, 0, Duration.ZERO);
        List<Place> taken = IntStream.range(0, 3).mapToObj(i -> places.take(person).orElseThrow()).toList();
        assertThat(places.take(person)).isEmpty();
        assertThat(places.take(UUID.randomUUID())).as("another person has his own").isPresent();
        taken.getFirst().close();
        taken.getFirst().close(); // a second time gives nothing back
        Optional<Place> again = places.take(person);
        assertThat(again).isPresent();
        assertThat(places.take(person)).isEmpty();
    }

    @Test
    void theOthersWaitInTheOrderTheyCameAndTheFirstOneTooManyDoesNot() throws Exception {
        PersonPlaces places = new PersonPlaces(4, 46, LONG);
        List<Place> atWork = IntStream.range(0, 4).mapToObj(i -> places.take(person).orElseThrow()).toList();
        List<Integer> order = Collections.synchronizedList(new ArrayList<>());
        List<Future<?>> waiting = new ArrayList<>();
        for (int i = 0; i < 46; i++) {
            int me = i;
            CompletableFuture<Thread> thread = new CompletableFuture<>();
            waiting.add(threads.submit(() -> {
                thread.complete(Thread.currentThread());
                try (Place mine = places.take(person).orElseThrow()) {
                    synchronized (order) {
                        order.add(me);
                    }
                }
            }));
            while (thread.get().getState() != Thread.State.TIMED_WAITING) { // it stands in the row before the next one comes
                Thread.onSpinWait();
            }
        }
        assertThat(places.inUse(person)).isEqualTo(50);
        assertThat(order).isEmpty();
        assertThat(places.take(person)).as("the 51st, although the wait is five minutes").isEmpty();
        assertThat(places.take("somebody else")).isPresent();
        atWork.getFirst().close(); // one place is enough for a row in order
        for (Future<?> f : waiting) {
            f.get(1, TimeUnit.MINUTES);
        }
        assertThat(order).containsExactlyElementsOf(IntStream.range(0, 46).boxed().toList());
        atWork.forEach(Place::close);
        assertThat(places.inUse(person)).isZero();
    }

    @Test
    void whoWaitedTooLongOrWasInterruptedLeavesTheRow() throws Exception {
        PersonPlaces places = new PersonPlaces(1, 2, Duration.ofMillis(30));
        Place first = places.take(person).orElseThrow();
        assertThat(places.take(person)).isEmpty();
        assertThat(places.inUse(person)).isEqualTo(1);

        PersonPlaces patient = new PersonPlaces(1, 1, LONG);
        Place held = patient.take(person).orElseThrow();
        Future<Boolean> interrupted = threads.submit(() -> {
            Thread.currentThread().interrupt();
            boolean none = patient.take(person).isEmpty();
            return none && Thread.interrupted();
        });
        assertThat(interrupted.get(1, TimeUnit.MINUTES)).isTrue();
        assertThat(patient.inUse(person)).isEqualTo(1);
        held.close();
        first.close();
        assertThat(places.callers()).isZero();
        assertThat(patient.callers()).isZero();
    }

    @Test
    void manyThreadsNeverHaveMoreThanTheirPlacesAndLeaveNothingBehind() throws Exception {
        PersonPlaces places = new PersonPlaces(4, 1000, LONG);
        java.util.concurrent.atomic.AtomicInteger now = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicInteger most = new java.util.concurrent.atomic.AtomicInteger();
        List<Future<?>> all = new ArrayList<>();
        for (int i = 0; i < 24; i++) {
            all.add(threads.submit(() -> {
                for (int n = 0; n < 200; n++) {
                    try (Place p = places.take(person).orElseThrow()) {
                        most.accumulateAndGet(now.incrementAndGet(), Math::max);
                        Thread.yield();
                        now.decrementAndGet();
                    }
                }
            }));
        }
        for (Future<?> f : all) {
            f.get(1, TimeUnit.MINUTES);
        }
        untilInUse(places, person, 0);
        assertThat(most.get()).isBetween(1, 4);
        assertThat(places.callers()).isZero();
    }

    @Test
    void impossibleFiguresAreRefused() {
        assertThatThrownBy(() -> new PersonPlaces(0, 0, Duration.ZERO)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PersonPlaces(1, -1, Duration.ZERO)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PersonPlaces(1, 0, Duration.ofSeconds(-1))).isInstanceOf(IllegalArgumentException.class);
    }
}
