package com.hsp.statement.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

/** F-012.1 D-13, AC-11.8: one file at a time; the next one waits and is then refused. */
class StatementFileGateTest {

    private static StatementFileGate gate(Duration wait) {
        return new StatementFileGate(new StatementProperties(1, 1, 1, 1, 1, 1, 1, wait, 1, Duration.ZERO, 1));
    }

    @Test
    void theSecondFileWaitsAndIsThenRefused() throws Exception {
        StatementFileGate gate = gate(Duration.ofMillis(50));
        CountDownLatch inside = new CountDownLatch(1);
        CountDownLatch leave = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newSingleThreadExecutor()) {
            Future<String> first = pool.submit(() -> gate.read(() -> {
                inside.countDown();
                try {
                    leave.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return "first";
            }));
            inside.await();
            assertThatThrownBy(() -> gate.read(() -> "second")).isInstanceOfSatisfying(HspException.class, e -> {
                assertThat(e.code()).isEqualTo(ErrorCode.STATEMENT_READER_BUSY);
                assertThat(e.properties()).containsEntry("retryAfterSeconds", 1L);
            });
            leave.countDown();
            assertThat(first.get()).isEqualTo("first");
        }
        assertThat(gate.read(() -> "third")).isEqualTo("third");
    }

    @Test
    void aFileThatCannotBeReadGivesThePlaceBack() {
        StatementFileGate gate = gate(Duration.ofMillis(1));
        assertThatThrownBy(() -> gate.read(() -> {
            throw new IllegalArgumentException("no");
        })).isInstanceOf(IllegalArgumentException.class);
        assertThat(gate.read(() -> "next")).isEqualTo("next");
    }
}
