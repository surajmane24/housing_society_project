package com.hsp.notification.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.notification.api.ChannelSender.SendResult;
import com.hsp.notification.delivery.DeliveryWorker.CallResult;
import com.hsp.notification.delivery.DeliveryWorker.SendTask;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * B-081 (F-025 AC-1.1, AC-1.2): the start of a provider call has two steps, the time and the state. A hook stops the send thread between
 * them while another thread waits for the answer: that thread must never count its wait from zero and give the message up at once.
 */
@Timeout(30)
class SendTaskOrderTest {

    private static final CallResult ACCEPTED = CallResult.sent(SendResult.accepted());

    private final ExecutorService threads = Executors.newFixedThreadPool(2);
    private final CountDownLatch between = new CountDownLatch(1);
    private final CountDownLatch goOn = new CountDownLatch(1);

    @AfterEach
    void stop() {
        goOn.countDown();
        threads.shutdownNow();
    }

    private void stopHere() {
        between.countDown();
        try {
            goOn.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static long in(long seconds) {
        return System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
    }

    @Test
    void waitingBetweenTheTwoStepsOfTheStartNeverGivesUpAtOnce() throws Exception {
        SendTask task = new SendTask(() -> ACCEPTED, in(20), this::stopHere);
        task.future = threads.submit(task);
        assertThat(between.await(5, TimeUnit.SECONDS)).isTrue();

        Future<CallResult> waiter = threads.submit(() -> task.await(TimeUnit.SECONDS.toNanos(30)));

        assertThatThrownBy(() -> waiter.get(300, TimeUnit.MILLISECONDS)).as("still waiting, neither an answer nor given up")
                .isInstanceOf(TimeoutException.class);
        goOn.countDown();
        assertThat(waiter.get(5, TimeUnit.SECONDS)).isSameAs(ACCEPTED);
    }

    /** The other side of the race: withdrawn between the two steps, the call never runs and is reported as not started. */
    @Test
    void withdrawnBetweenTheTwoStepsNeverCallsTheProvider() throws Exception {
        AtomicBoolean called = new AtomicBoolean();
        SendTask task = new SendTask(() -> {
            called.set(true);
            return ACCEPTED;
        }, in(20), this::stopHere);
        task.future = threads.submit(task);
        assertThat(between.await(5, TimeUnit.SECONDS)).isTrue();

        assertThat(task.withdraw()).isTrue();
        goOn.countDown();

        assertThatThrownBy(() -> task.await(TimeUnit.SECONDS.toNanos(30))).isInstanceOf(SendTask.NotStarted.class);
        threads.shutdown();
        assertThat(threads.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
        assertThat(called).isFalse();
    }
}
