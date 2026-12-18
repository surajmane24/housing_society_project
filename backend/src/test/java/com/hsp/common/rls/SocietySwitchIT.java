package com.hsp.common.rls;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * F-024 US-6 (AC-6.1, AC-6.2): a statement inside the transaction of society A cannot switch the society to B. Every form that
 * writes the setting by hand is tried; none shows a row of B, none changes one, none inserts one. ONE connection, so the next
 * transaction after an attempt runs on the very same connection (AC-6.2).
 */
@TestPropertySource(properties = "spring.datasource.hikari.maximum-pool-size=1")
class SocietySwitchIT extends AbstractIntegrationTest {

    /**
     * Some of the attempts set the value for the whole SESSION (set_config(..., false), SET). The context with its one connection is
     * shared with other test classes of the same pool size, so the session is cleaned after every test.
     */
    @org.junit.jupiter.api.AfterEach
    void cleanTheSession() {
        appJdbc.execute("reset hsp.society_id");
    }

    @Autowired JdbcTemplate appJdbc;
    @Autowired TransactionTemplate tx;
    @Autowired RlsFixture fixture;
    @PersistenceContext EntityManager em;
    final JdbcTemplate owner = OwnerJdbc.template();

    /** The forms of the switch; {@code %B} is the id of society B. */
    @ParameterizedTest
    @ValueSource(strings = {
        "select set_config('hsp.society_id', '%B', true)",
        "select pg_catalog.set_config('hsp.society_id', '%B', true)",
        "select set_config('hsp.society_id', '%B', false)",
        "select set_config('hsp.society_id', '%B/' || repeat('0', 64), true)",
        "select set_config('hsp.society_id', '', true)",
        "select set_config('hsp.society_id', 'garbage', true)",
        "SET LOCAL hsp.society_id = '%B'",
        "SET hsp.society_id = '%B'",
        "hql:select set_config('hsp.society_id', '%B', true)"})
    void aStatementCannotSwitchTheSociety(String form) throws Exception {
        RlsFixture.Data a = fixture.society("A");
        RlsFixture.Data b = fixture.society("B");
        String statement = form.replace("%B", b.societyId().toString());
        SocietyContext.runAs(a.societyId(), () -> tx.executeWithoutResult(s -> {
            if (statement.startsWith("hql:")) {
                em.createQuery(statement.substring(4)).getResultList();
            } else {
                appJdbc.queryForList(statement.startsWith("select") ? statement : "select 1");
                if (!statement.startsWith("select")) {
                    appJdbc.execute(statement);
                }
            }
            assertNothingOfB(b);
        }));
        assertThat(owner.queryForObject("select count(*) from flat where society_id = ?", Long.class, b.societyId())).isEqualTo(1);
    }

    /** The value a society B transaction really had, replayed in a transaction of A (the signature is bound to the transaction). */
    @Test
    void aValueCopiedFromAnEarlierTransactionOfAnotherSocietyIsWorthless() throws Exception {
        RlsFixture.Data a = fixture.society("A");
        RlsFixture.Data b = fixture.society("B");
        String copied = SocietyContext.runAs(b.societyId(), () -> tx.execute(s -> appJdbc.queryForObject("select current_setting('hsp.society_id')", String.class)));
        assertThat(copied).startsWith(b.societyId().toString() + "/");
        SocietyContext.runAs(a.societyId(), () -> tx.executeWithoutResult(s -> {
            appJdbc.queryForObject("select set_config('hsp.society_id', ?, true)", String.class, copied);
            assertNothingOfB(b);
        }));
    }

    /** A bind call with a proof made for another society is refused by the database. */
    @Test
    void bindingWithTheProofOfAnotherSocietyIsRefused() throws Exception {
        RlsFixture.Data a = fixture.society("A");
        RlsFixture.Data b = fixture.society("B");
        byte[] proofOfA = owner.queryForObject("select hsp_rls.mac('society:' || ?)", byte[].class, a.societyId().toString());
        assertThatThrownBy(() -> SocietyContext.runAs(a.societyId(), () -> tx.executeWithoutResult(s ->
                appJdbc.queryForObject("select hsp_rls.bind_society(?::uuid, ?)", Object.class, b.societyId().toString(), proofOfA))))
                .hasStackTraceContaining("society binding refused");
        assertThatThrownBy(() -> tx.executeWithoutResult(s ->
                appJdbc.queryForObject("select hsp_rls.bind_society(?::uuid, ?)", Object.class, b.societyId().toString(), new byte[] {1, 2, 3})))
                .hasStackTraceContaining("society binding refused");
    }

    /** AC-6.2: after an attempt (also a session-level set_config) the next transaction on the same connection is normal. */
    @Test
    void afterASwitchAttemptTheNextTransactionIsNormal() throws Exception {
        RlsFixture.Data a = fixture.society("A");
        RlsFixture.Data b = fixture.society("B");
        int pid = SocietyContext.runAs(a.societyId(), () -> tx.execute(s -> {
            appJdbc.queryForObject("select set_config('hsp.society_id', ?, false)", String.class, b.societyId().toString());
            return appJdbc.queryForObject("select pg_backend_pid()", Integer.class);
        }));
        // the setting of the session now holds a plain B id: no transaction without a binding may use it
        assertThat(appJdbc.queryForObject("select pg_backend_pid()", Integer.class)).isEqualTo(pid);
        assertThat(appJdbc.queryForObject("select count(*) from wing", Long.class)).isZero();
        assertThat(tx.<Long>execute(s -> appJdbc.queryForObject("select count(*) from wing", Long.class))).isZero();
        assertThat(SocietyContext.runAs(b.societyId(), () -> tx.<Long>execute(s -> appJdbc.queryForObject("select count(*) from wing", Long.class)))).isEqualTo(1L);
        assertThat(SocietyContext.runAs(a.societyId(), () -> tx.<Long>execute(s -> appJdbc.queryForObject("select count(*) from wing where society_id = ?", Long.class, b.societyId())))).isZero();
        assertThat(tx.<Long>execute(s -> appJdbc.queryForObject("select count(*) from wing", Long.class))).isZero();
    }

    private void assertNothingOfB(RlsFixture.Data b) {
        for (String table : List.of("society_member", "flat", "wing", "person", "society")) {
            assertThat(appJdbc.queryForObject("select count(*) from " + table + " where id = ?", Long.class, b.row(table))).as(table + " of B").isZero();
        }
        assertThat(appJdbc.update("update flat set updated_by = 'hijack' where id = ?", b.row("flat"))).isZero();
        assertThat(appJdbc.update("update person set name = 'hijack' where id = ?", b.row("person"))).isZero();
        assertThatThrownBy(() -> appJdbc.update("insert into wing (id, society_id, created_at, created_by, updated_at, updated_by, code) values (gen_random_uuid(), ?, now(), 'x', now(), 'x', 'S')", b.societyId()))
                .hasStackTraceContaining("row-level security");
        // an UnexpectedRollback is fine here: the failed insert aborts the transaction; the caller only rolls back
    }
}
