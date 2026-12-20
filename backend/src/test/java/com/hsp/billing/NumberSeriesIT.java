package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.billing.entity.SeriesKind;
import com.hsp.billing.service.BillingLock;
import com.hsp.billing.service.NumberSeries;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** F-005 T-3: gapless numbers per series (BILL and RECEIPT) and financial year; the limit; a rolled-back transaction loses no number. */
class NumberSeriesIT extends AbstractIntegrationTest {

    @Autowired NumberSeries numbers;
    @Autowired BillingLock lock;
    @Autowired TestLogin login;
    @Autowired TransactionTemplate tx;
    final JdbcTemplate owner = OwnerJdbc.template();

    private <T> T inSociety(UUID society, java.util.function.Supplier<T> body) {
        return SocietyContext.runAs(society, () -> tx.execute(s -> {
            lock.acquire();
            return body.get();
        }));
    }

    private int last(UUID society, String series, String fy) {
        return owner.queryForObject("select last_number from bill_sequence where society_id = ? and series = ? and financial_year = ?", Integer.class, society, series, fy);
    }

    @Test
    void billsAndReceiptsHaveTheirOwnGaplessSeries() {
        UUID society = login.active(Set.of(Role.SOCIETY_ADMIN)).society().getId();
        assertThat(inSociety(society, () -> numbers.take(SeriesKind.BILL, "2026-27", 3))).isEqualTo(1);
        assertThat(inSociety(society, () -> numbers.take(SeriesKind.RECEIPT, "2026-27", 1))).isEqualTo(1);
        assertThat(inSociety(society, () -> numbers.take(SeriesKind.BILL, "2026-27", 2))).isEqualTo(4);
        assertThat(inSociety(society, () -> numbers.take(SeriesKind.RECEIPT, "2026-27", 1))).isEqualTo(2);
        assertThat(inSociety(society, () -> numbers.take(SeriesKind.RECEIPT, "2027-28", 1))).as("a new financial year starts at 1").isEqualTo(1);
        assertThat(last(society, "BILL", "2026-27")).isEqualTo(5);
        assertThat(last(society, "RECEIPT", "2026-27")).isEqualTo(2);
    }

    @Test
    void theLimitIs999999AndNothingIsUsedWhenItIsPassed() {
        UUID society = login.active(Set.of(Role.SOCIETY_ADMIN)).society().getId();
        inSociety(society, () -> numbers.take(SeriesKind.RECEIPT, "2026-27", 1));
        owner.update("update bill_sequence set last_number = 999998 where society_id = ? and series = 'RECEIPT'", society);
        assertThat(inSociety(society, () -> numbers.take(SeriesKind.RECEIPT, "2026-27", 1))).isEqualTo(999_999);
        assertThatThrownBy(() -> inSociety(society, () -> numbers.take(SeriesKind.RECEIPT, "2026-27", 1))).isInstanceOf(NumberSeries.LimitReached.class);
        assertThatThrownBy(() -> inSociety(society, () -> numbers.take(SeriesKind.BILL, "2026-27", 1_000_000))).isInstanceOf(NumberSeries.LimitReached.class);
        assertThat(last(society, "RECEIPT", "2026-27")).isEqualTo(999_999);
    }

    @Test
    void aRolledBackTransactionLosesNoNumber() {
        UUID society = login.active(Set.of(Role.SOCIETY_ADMIN)).society().getId();
        inSociety(society, () -> numbers.take(SeriesKind.RECEIPT, "2026-27", 1));
        assertThatThrownBy(() -> inSociety(society, () -> {
            numbers.take(SeriesKind.RECEIPT, "2026-27", 1);
            throw new IllegalStateException("fails after the number was taken");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(inSociety(society, () -> numbers.take(SeriesKind.RECEIPT, "2026-27", 1))).isEqualTo(2);
    }

    @Test
    void numbersCannotBeTakenWithoutTheBillingLock() {
        UUID society = login.active(Set.of(Role.SOCIETY_ADMIN)).society().getId();
        assertThatThrownBy(() -> SocietyContext.runAs(society, () -> tx.execute(s -> numbers.take(SeriesKind.BILL, "2026-27", 1)))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void waitingForTheLockGivesUpAfterAboutThreeSeconds() throws Exception {
        LoggedIn a = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID society = a.society().getId();
        java.util.concurrent.CountDownLatch held = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
        var pool = java.util.concurrent.Executors.newSingleThreadExecutor();
        var holder = pool.submit(() -> SocietyContext.runAs(society, () -> tx.execute(s -> {
            lock.acquire();
            held.countDown();
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return null;
        })));
        try {
            held.await();
            long start = System.nanoTime();
            assertThatThrownBy(() -> SocietyContext.runAs(society, () -> tx.execute(s -> {
                lock.acquireWaiting();
                return null;
            }))).isInstanceOf(com.hsp.common.error.HspException.class).hasMessageContaining("lock");
            long ms = (System.nanoTime() - start) / 1_000_000;
            assertThat(ms).isBetween(2_800L, 6_000L);
        } finally {
            release.countDown();
            holder.get();
            pool.shutdown();
        }
        // after the holder is done, waiting works at once
        SocietyContext.runAs(society, () -> tx.execute(s -> {
            lock.acquireWaiting();
            return null;
        }));
    }
}
