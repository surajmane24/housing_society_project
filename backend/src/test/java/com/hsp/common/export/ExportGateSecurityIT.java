package com.hsp.common.export;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.audit.AuditLog;
import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.export.ExportGate.Content;
import com.hsp.common.limit.LimitRows;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.Clock;
import java.time.Duration;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** F-012, written by the security tester: the limits of the exports against somebody who wants to use up the server, and the table that counts them (V28). */
class ExportGateSecurityIT extends AbstractIntegrationTest {

    @Autowired PlatformTransactionManager transactions;
    @Autowired AdvisoryLock locks;
    @Autowired ExportTries tries;
    @Autowired AuditLog audit;
    @Autowired ExportNames names;
    @Autowired Clock clock;
    @Autowired JdbcClient jdbc;
    @Autowired TestLogin login;
    @Autowired TransactionTemplate tx;

    private final JdbcTemplate owner = OwnerJdbc.template();

    private ExportGate server(Duration timeLimit) {
        return new ExportGate(new ExportProperties(2, Duration.ofMillis(200), 30, timeLimit, null, null), transactions, locks, tries, audit, names, clock);
    }

    private static ExportedFile make(ExportGate server, LoggedIn who, Supplier<Content> work) {
        CurrentUser user = new CurrentUser(who.person().getId(), who.member().getId(), who.society().getId(), who.sessionId(), Set.of());
        return SocietyContext.runAs(who.society().getId(), () -> server.make(user, ExportKind.DUES, ExportFormat.XLSX, work));
    }

    private int counted(LoggedIn who) {
        return owner.queryForObject("select count(*) from export_attempt where member_id = ?", Integer.class, who.member().getId());
    }

    /** The application's own connection, bound to society A, with rows of society B in the table. */
    @Test
    void theCountCannotBeReadWrittenOrTakenBackAcrossSocieties() {
        LoggedIn a = login.active(Set.of(Role.TREASURER));
        LoggedIn b = login.active(Set.of(Role.TREASURER));
        make(server(Duration.ofSeconds(60)), b, ExportSupport::content);
        assertThat(this.<Integer>as(a, () -> jdbc.sql("select count(*) from export_attempt where member_id = :m").param("m", b.member().getId()).query(Integer.class).single())).isZero();
        String insert = "insert into export_attempt (id, society_id, member_id, made_at) values (gen_random_uuid(), :s, :m, now())";
        // 30 invented rows would lock the treasurer of B out of his own exports
        refused(a, () -> jdbc.sql(insert).param("s", b.society().getId()).param("m", b.member().getId()).update());
        // the member of B under the society of A: the key over both columns refuses it
        refused(a, () -> jdbc.sql(insert).param("s", a.society().getId()).param("m", b.member().getId()).update());
        for (String sql : new String[] {"update export_attempt set made_at = now() - interval '2 hours'", "delete from export_attempt", "truncate export_attempt", "alter table export_attempt disable row level security",
                "drop table export_attempt"}) {
            refused(a, () -> jdbc.sql(sql).update());
        }
        // the only way to delete takes no age and leaves everything that still counts
        as(a, () -> jdbc.sql("select hsp_rls.purge_export_attempts()").query(Integer.class).single());
        assertThat(counted(b)).isEqualTo(1);
        assertThat(owner.queryForObject("select count(*) from information_schema.routine_privileges where routine_name = 'purge_export_attempts' and grantee = 'PUBLIC'", Integer.class)).isZero();
        assertThat(owner.queryForList("select privilege_type from information_schema.role_table_grants where table_name = 'export_attempt' and grantee = 'hsp_app'", String.class))
                .containsExactlyInAnyOrder("SELECT", "INSERT");
    }

    private <T> T as(LoggedIn who, Supplier<T> work) {
        return SocietyContext.runAs(who.society().getId(), () -> tx.execute(s -> work.get()));
    }

    private void refused(LoggedIn who, Supplier<Integer> work) {
        assertThatThrownBy(() -> as(who, work)).isInstanceOf(org.springframework.dao.DataAccessException.class);
    }

    /**
     * SEC-2, B-083 (turned round from knownGap_): both ends of the time limit, a statement that the database cancels and the limit of the transaction seen before the next
     * statement, give an answer of their own, and the try counts; so the 31st slow file of an hour is refused like every other.
     */
    @Test
    void sec2_aFileOverTheTimeLimitHasItsOwnAnswerAndIsCounted() {
        LoggedIn asha = login.active(Set.of(Role.TREASURER));
        ExportGate server = server(Duration.ofSeconds(1));
        tookTooLong(server, asha, () -> jdbc.sql("select 1 from pg_sleep(5)").query(Integer.class).single());
        assertThat(counted(asha)).isEqualTo(1);
        tookTooLong(server, asha, () -> {
            try {
                Thread.sleep(1_100); // the work itself is slow, no statement is
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            jdbc.sql("select 1").query(Integer.class).single();
        });
        assertThat(counted(asha)).isEqualTo(2);
        assertThat(owner.queryForObject("select count(*) from audit_log where action = 'EXPORT' and society_id = ?", Integer.class, asha.society().getId())).as("no file, no audit row").isZero();
        assertThat(make(server(Duration.ofSeconds(60)), asha, ExportSupport::content).content()).as("the place and the lock are free again").isNotEmpty();
        owner.update("insert into export_attempt (id, society_id, member_id, made_at) select gen_random_uuid(), society_id, member_id, now() from export_attempt, generate_series(1, 9) where member_id = ?",
                asha.member().getId());
        assertThatThrownBy(() -> make(server, asha, ExportSupport::content)).isInstanceOfSatisfying(HspException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.RATE_LIMITED));
    }

    private void tookTooLong(ExportGate server, LoggedIn who, Runnable slow) {
        assertThatThrownBy(() -> make(server, who, () -> {
            slow.run();
            return ExportSupport.content();
        })).isInstanceOfSatisfying(HspException.class, e -> {
            assertThat(e.code()).isEqualTo(ErrorCode.EXPORT_TOOK_TOO_LONG);
            SocietyContext.runAs(who.society().getId(), () -> LimitRows.recordRefusal(e)); // as the error handler does
        });
    }

    /** SEC-3, B-004 (turned round from knownGap_): a society holds one place of a server at most, so two people of one society cannot make everybody else wait. */
    @Test
    void sec3_oneSocietyHoldsOnePlaceSoAnotherSocietyMakesItsFile() throws Exception {
        ExportGate server = server(Duration.ofSeconds(60));
        LoggedIn first = login.active(Set.of(Role.TREASURER));
        LoggedIn second = login.active(first.society(), Set.of(Role.SOCIETY_ADMIN));
        LoggedIn other = login.active(Set.of(Role.TREASURER));
        LoggedIn third = login.active(Set.of(Role.TREASURER));
        CountDownLatch go = new CountDownLatch(1);
        CompletableFuture<ExportedFile> one = slowFile(server, first, go);
        try {
            long start = System.nanoTime();
            busy(() -> make(server, second, ExportSupport::content));
            assertThat(Duration.ofNanos(System.nanoTime() - start)).as("it waits for slot-wait first").isGreaterThanOrEqualTo(Duration.ofMillis(200));
            assertThat(counted(second)).isZero();
            CompletableFuture<ExportedFile> two = slowFile(server, other, go);
            busy(() -> make(server, third, ExportSupport::content)); // both places are taken, by two societies
            busy(() -> make(server, second, ExportSupport::content));
            go.countDown();
            assertThat(two.join().content()).isNotEmpty();
        } finally {
            go.countDown();
        }
        assertThat(one.join().content()).isNotEmpty();
        // both places are free again, also after refusals and an error
        assertThatThrownBy(() -> make(server, first, () -> {
            throw new IllegalStateException("broken by the test");
        })).isInstanceOf(IllegalStateException.class);
        CountDownLatch again = new CountDownLatch(1);
        CompletableFuture<ExportedFile> held = slowFile(server, second, again);
        try {
            assertThat(make(server, third, ExportSupport::content).content()).isNotEmpty();
        } finally {
            again.countDown();
        }
        assertThat(held.join().content()).isNotEmpty();
    }

    /** The second person of the society gets the place as soon as the first is done, when that is within the waiting time. */
    @Test
    void sec3_aColleagueWaitsForThePlaceOfTheSociety() throws Exception {
        ExportGate server = new ExportGate(new ExportProperties(2, Duration.ofSeconds(30), 30, Duration.ofSeconds(60), null, null), transactions, locks, tries, audit, names, clock);
        LoggedIn first = login.active(Set.of(Role.TREASURER));
        LoggedIn second = login.active(first.society(), Set.of(Role.SOCIETY_ADMIN));
        CountDownLatch go = new CountDownLatch(1);
        CompletableFuture<ExportedFile> one = slowFile(server, first, go);
        CompletableFuture<ExportedFile> two = CompletableFuture.supplyAsync(() -> make(server, second, ExportSupport::content), task -> new Thread(task).start());
        Thread.sleep(300);
        assertThat(two).isNotDone();
        go.countDown();
        assertThat(one.join().content()).isNotEmpty();
        assertThat(two.get(20, java.util.concurrent.TimeUnit.SECONDS).content()).isNotEmpty();
    }

    /** A file that is being made until {@code go}; returns when it has its place. */
    private CompletableFuture<ExportedFile> slowFile(ExportGate server, LoggedIn who, CountDownLatch go) throws InterruptedException {
        CountDownLatch inside = new CountDownLatch(1);
        CompletableFuture<ExportedFile> file = CompletableFuture.supplyAsync(() -> make(server, who, () -> {
            inside.countDown();
            try {
                go.await();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            return ExportSupport.content();
        }), task -> new Thread(task).start());
        assertThat(inside.await(20, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
        return file;
    }

    private static void busy(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(HspException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.EXPORT_SERVER_BUSY));
    }
}
