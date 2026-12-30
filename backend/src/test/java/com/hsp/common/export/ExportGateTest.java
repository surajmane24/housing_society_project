package com.hsp.common.export;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hsp.common.audit.AuditLog;
import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.export.ExportGate.Content;
import com.hsp.common.security.CurrentUser;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.function.Supplier;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** F-012 AC-11.7, AC-11.9, Q22: one file of a person at a time, two files on a server, and every place is given back. */
class ExportGateTest {

    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final AdvisoryLock locks = mock(AdvisoryLock.class);
    private final ExportTries tries = mock(ExportTries.class);
    private final AuditLog audit = mock(AuditLog.class);
    private final ExportNames names = mock(ExportNames.class);
    /** 23:50 in UTC on 26 December is 27 December in India. */
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-26T23:50:00Z"), ZoneOffset.UTC);
    private ExportGate gate;

    @BeforeEach
    void setUp() {
        when(transactions.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(locks.tryLock(anyString())).thenReturn(true);
        when(names.society(any())).thenReturn("Shanti Niketan");
        when(names.person(any())).thenReturn("Asha Patil");
        gate = new ExportGate(new ExportProperties(2, Duration.ofMillis(150), null, null, null, null), transactions, locks, tries, audit, names, clock);
    }

    private static CurrentUser person() {
        return new CurrentUser(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), Set.of());
    }

    private ExportedFile make(CurrentUser who, Supplier<Content> work) {
        return gate.make(who, ExportKind.DUES, ExportFormat.XLSX, work);
    }

    private static void refused(ErrorCode code, ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(HspException.class, e -> assertThat(e.code()).isEqualTo(code));
    }

    /** An export that has begun and goes on until {@code go}. */
    private CompletableFuture<ExportedFile> running(CurrentUser who, CountDownLatch go) throws InterruptedException {
        CountDownLatch started = new CountDownLatch(1);
        CompletableFuture<ExportedFile> f = CompletableFuture.supplyAsync(() -> make(who, () -> {
            started.countDown();
            await(go);
            return ExportSupport.content();
        }), r -> new Thread(r).start());
        started.await();
        return f;
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void theSecondExportOfAPersonIsRefusedAtOnceAndTheNextOneAfterwardsWorks() throws Exception {
        CurrentUser asha = person();
        CountDownLatch go = new CountDownLatch(1);
        var first = running(asha, go);
        long t = System.nanoTime();
        refused(ErrorCode.EXPORT_IN_PROGRESS, () -> make(asha, ExportSupport::content));
        assertThat(Duration.ofNanos(System.nanoTime() - t)).as("without waiting for a place").isLessThan(Duration.ofMillis(140));
        go.countDown();
        assertThat(first.get().content()).isNotEmpty();
        assertThat(make(asha, ExportSupport::content).fileName()).isEqualTo("HSP-test-report-2026-12-2026-12-27.xlsx");
    }

    @Test
    void theThirdFileOnAServerWaitsAndIsRefusedAndPlacesAreGivenBack() throws Exception {
        CountDownLatch go = new CountDownLatch(1);
        var one = running(person(), go);
        var two = running(person(), go);
        CurrentUser third = person();
        assertThatThrownBy(() -> make(third, ExportSupport::content)).isInstanceOfSatisfying(HspException.class, e -> {
            assertThat(e.code()).isEqualTo(ErrorCode.EXPORT_SERVER_BUSY);
            assertThat(e.code().status().value()).as("never a server error").isEqualTo(429);
            assertThat(e.properties()).containsEntry("retryAfterSeconds", 60);
        });
        go.countDown();
        one.get();
        two.get();
        assertThat(make(third, ExportSupport::content).content()).as("and he is not taken for somebody with a running export").isNotEmpty();
    }

    /** Four failures in a row on a server with two places: a lost place would show at the third. */
    @Test
    void aFailureGivesThePlaceBackAndLeavesNoTrace() {
        CurrentUser asha = person();
        for (int i = 0; i < 4; i++) {
            assertThatIllegalStateException().isThrownBy(() -> make(asha, () -> {
                throw new IllegalStateException("broken by the test");
            }));
        }
        verify(tries, never()).record(any(), any());
        verify(audit, never()).record(any(), any(), any(), any());
        assertThat(make(asha, ExportSupport::content).content()).isNotEmpty();
    }

    @Test
    void theSamePersonOnAnotherServerIsRefused() {
        when(locks.tryLock(anyString())).thenReturn(false);
        refused(ErrorCode.EXPORT_IN_PROGRESS, () -> make(person(), () -> {
            throw new AssertionError("nothing may be read");
        }));
    }

    @Test
    void anExportIsNeverMadeInsideATransactionOfItsCaller() {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        try {
            assertThatIllegalStateException().isThrownBy(() -> make(person(), ExportSupport::content));
        } finally {
            TransactionSynchronizationManager.setActualTransactionActive(false);
        }
    }

    @Test
    void theTransactionHasOneSnapshotAndATimeLimit() {
        make(person(), ExportSupport::content);
        var definition = org.mockito.ArgumentCaptor.forClass(TransactionDefinition.class);
        verify(transactions).getTransaction(definition.capture());
        assertThat(definition.getValue().getIsolationLevel()).isEqualTo(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        assertThat(definition.getValue().getTimeout()).isEqualTo(120);
        assertThat(definition.getValue().isReadOnly()).isFalse();
    }

    @Test
    void theLimitsOfTheRows() {
        gate.refuseTooLarge(ExportFormat.PDF, 2_000, 10_000);
        gate.refuseTooLarge(ExportFormat.XLSX, 10_000, 10_000);
        assertThatThrownBy(() -> gate.refuseTooLarge(ExportFormat.PDF, 2_001, 10_000)).isInstanceOfSatisfying(HspException.class,
                e -> assertThat(e.properties()).containsEntry("reason", "PDF_ROWS").containsEntry("limit", 2_000));
        assertThatThrownBy(() -> gate.refuseTooLarge(ExportFormat.XLSX, 10_001, 10_000)).isInstanceOfSatisfying(HspException.class,
                e -> assertThat(e.properties()).containsEntry("reason", "ROWS").containsEntry("limit", 10_000));
    }
}
