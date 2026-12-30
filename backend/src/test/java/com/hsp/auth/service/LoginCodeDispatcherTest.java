package com.hsp.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.hsp.auth.config.HspAuthProperties;
import com.hsp.auth.service.LoginCodeResolver.Pending;
import com.hsp.auth.service.LoginCodeSender.Outcome;
import com.hsp.auth.service.LoginCodeSender.Result;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.testsupport.MutableClock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** F-025 AC-3.5, 3.6, 3.11 and design 5.4: the two stages after the answer, their queues, the tries and the log lines. No server, no database. */
@ExtendWith(OutputCaptureExtension.class)
class LoginCodeDispatcherTest {

    private static final String DROP_TEXT = "login codes were not sent: the queue was full";
    private static final LoginCodeMail MAIL = new LoginCodeMail("asha.p@example.in", "Asha", "Green Park", UUID.randomUUID(), "en", "482913",
            Duration.ofMinutes(10));

    private final LoginCodeResolver resolver = mock(LoginCodeResolver.class);
    private final MutableClock clock = new MutableClock();
    private final List<Long> calls = new CopyOnWriteArrayList<>();
    private final CountDownLatch release = new CountDownLatch(1);
    private LoginCodeDispatcher dispatcher;

    @AfterEach
    void stop() {
        release.countDown();
        if (dispatcher != null) {
            dispatcher.stop();
        }
    }

    private interface Try {
        Result send() throws Exception;
    }

    private LoginCodeDispatcher start(boolean async, int resolveQueue, int sendQueue, Duration tryTimeout, Try sender) {
        when(resolver.resolve(any())).thenReturn(Optional.of(MAIL));
        HspAuthProperties props = mock(HspAuthProperties.class);
        when(props.resolveQueue()).thenReturn(resolveQueue);
        when(props.sendQueue()).thenReturn(sendQueue);
        when(props.sendTries()).thenReturn(List.of(Duration.ZERO, Duration.ofMillis(60), Duration.ofMillis(180)));
        when(props.sendTryTimeout()).thenReturn(tryTimeout);
        LoginCodeSender bean = mock(LoginCodeSender.class);
        when(bean.send(any())).thenAnswer(call -> {
            calls.add(System.nanoTime());
            return sender.send();
        });
        @SuppressWarnings("unchecked")
        ObjectProvider<LoginCodeSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(bean);
        dispatcher = new LoginCodeDispatcher(resolver, provider, props, clock, async);
        return dispatcher;
    }

    private static Pending pending() {
        return new Pending(UUID.randomUUID(), MobileNumber.of("9876543210"), "482913", false);
    }

    private Result blocked() throws InterruptedException {
        release.await();
        return Result.OK;
    }

    private static void await(BooleanSupplier condition) throws InterruptedException {
        for (int i = 0; i < 1000 && !condition.getAsBoolean(); i++) {
            Thread.sleep(10);
        }
        assertThat(condition.getAsBoolean()).isTrue();
    }

    private static List<String> lines(CapturedOutput output, String text) {
        return output.getAll().lines().filter(l -> l.contains(text)).toList();
    }

    /** The log pattern depends on the test that ran before in the same process, so the name of the class may be shortened. */
    private static List<String> warnings(CapturedOutput output) {
        return output.getAll().lines().filter(l -> l.matches(".* WARN .*hsp\\.auth\\..*")).toList();
    }

    /** AC-3.6: what does not fit is dropped, with one line a minute that counts the codes since the last line and holds nothing else. */
    @Test
    void aFullSendQueueDropsTheCodeAndCountsItOnceAMinute(CapturedOutput output) throws Exception {
        int queue = 200;
        start(true, 1000, queue, Duration.ofSeconds(30), this::blocked);
        AtomicInteger resolved = new AtomicInteger();
        when(resolver.resolve(any())).thenAnswer(call -> {
            resolved.incrementAndGet();
            return Optional.of(MAIL);
        });
        int taken = LoginCodeDispatcher.SEND_THREADS + queue;
        for (int i = 0; i < taken; i++) {
            dispatcher.resolve(pending());
        }
        await(() -> resolved.get() == taken && calls.size() == LoginCodeDispatcher.SEND_THREADS);
        assertThat(lines(output, DROP_TEXT)).isEmpty();

        for (int i = 0; i < 5; i++) {
            dispatcher.resolve(pending());
        }
        await(() -> resolved.get() == taken + 5 && !lines(output, DROP_TEXT).isEmpty());
        assertThat(lines(output, DROP_TEXT)).singleElement().asString().endsWith(" 1 " + DROP_TEXT);
        clock.advance(Duration.ofSeconds(61));
        dispatcher.resolve(pending());
        await(() -> lines(output, DROP_TEXT).size() == 2);
        assertThat(lines(output, DROP_TEXT).get(1)).as("four of the first minute and the new one").endsWith(" 5 " + DROP_TEXT);
        assertThat(output.getAll()).doesNotContain("482913").doesNotContain("asha").doesNotContain("9876543210");

        release.countDown();
        await(() -> calls.size() == taken);
    }

    /** AC-4.3: the request thread is never kept, also when both stages are busy and the queue is full. */
    @Test
    void theCallerNeverWaits(CapturedOutput output) throws Exception {
        start(true, 3, 3, Duration.ofSeconds(30), this::blocked);
        when(resolver.resolve(any())).thenAnswer(call -> {
            release.await();
            return Optional.empty();
        });
        long before = System.nanoTime();
        for (int i = 0; i < 50; i++) {
            dispatcher.resolve(pending());
        }
        assertThat(Duration.ofNanos(System.nanoTime() - before)).isLessThan(Duration.ofSeconds(1));
        assertThat(lines(output, DROP_TEXT)).hasSize(1);
    }

    /** AC-3.5: at most three tries, at their times, and only while the server certainly did not take the mail. */
    @Test
    void aTemporaryErrorIsTriedThreeTimesAndGivenUpWithOneLine(CapturedOutput output) {
        LoginCodeDispatcher started = start(false, 1, 1, Duration.ofSeconds(5), () -> new Result(Outcome.TEMPORARY, "NO_CONNECTION"));
        long before = System.nanoTime(); // the tries are planned from the beginning of the sending; the first one may arrive late
        started.resolve(pending());
        assertThat(calls).hasSize(3);
        assertThat(Duration.ofNanos(calls.get(1) - before)).as("the second try").isGreaterThanOrEqualTo(Duration.ofMillis(60));
        assertThat(Duration.ofNanos(calls.get(2) - before)).as("the third try").isGreaterThanOrEqualTo(Duration.ofMillis(180));
        assertThat(warnings(output)).singleElement().asString().endsWith("A login code could not be sent (NO_CONNECTION)");
    }

    @Test
    void aLaterTryThatSucceedsLeavesNoLine(CapturedOutput output) {
        start(false, 1, 1, Duration.ofSeconds(5), () -> calls.size() < 2 ? new Result(Outcome.TEMPORARY, "PROVIDER_BUSY") : Result.OK).resolve(pending());
        assertThat(calls).hasSize(2);
        assertThat(warnings(output)).isEmpty();
    }

    @Test
    void aRefusedMailAndAnUnexpectedErrorAreNotTriedAgain(CapturedOutput output) {
        start(false, 1, 1, Duration.ofSeconds(5), () -> new Result(Outcome.FAILED, "ADDRESS_REFUSED")).resolve(pending());
        assertThat(calls).hasSize(1);
        start(false, 1, 1, Duration.ofSeconds(5), () -> {
            throw new IllegalStateException("asha.p@example.in 482913");
        }).resolve(pending());
        assertThat(calls).hasSize(2);
        assertThat(warnings(output)).hasSize(2).last().asString().endsWith("A login code could not be sent (IllegalStateException)");
        assertThat(output.getAll()).doesNotContain("482913").doesNotContain("asha.p");
    }

    /** AC-3.5: a try that takes too long is given up and may have been delivered, so it is the last one. */
    @Test
    void aTryThatIsGivenUpIsNotRepeated(CapturedOutput output) {
        long before = System.nanoTime();
        start(false, 1, 1, Duration.ofMillis(150), this::blocked).resolve(pending());
        assertThat(Duration.ofNanos(System.nanoTime() - before)).isBetween(Duration.ofMillis(100), Duration.ofSeconds(5));
        assertThat(calls).hasSize(1);
        assertThat(warnings(output)).singleElement().asString().endsWith("A login code could not be sent (TIMEOUT)");
    }

    /** AC-3.11: a stop of the server loses what waits; nothing of it is sent afterwards. */
    @Test
    void aStopEmptiesTheQueues() throws Exception {
        start(true, 100, 100, Duration.ofSeconds(30), this::blocked);
        for (int i = 0; i < 40; i++) {
            dispatcher.resolve(pending());
        }
        await(() -> calls.size() == LoginCodeDispatcher.SEND_THREADS);
        dispatcher.stop();
        release.countDown();
        Thread.sleep(200);
        assertThat(calls).hasSize(LoginCodeDispatcher.SEND_THREADS);
        dispatcher.resolve(pending()); // no error after the stop
    }
}
