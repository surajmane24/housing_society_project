package com.hsp.common.rls;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestDatabase;
import com.hsp.common.testsupport.probe.SocietyProbeService;
import com.hsp.testrecord.repository.TestRecordRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * F-024 US-3 and US-4 (AC-3.1 to 3.5, 3.7, 4.2, 4.3): the society of the transaction reaches the database, a statement outside a
 * bound transaction sees nothing, and native SQL cannot reach another society. ONE connection (pool size 1), so every statement and
 * every "next transaction" runs on the same physical connection; the pid is checked. Nothing here asserts isolation through the owner
 * helper: isolation is read through the application paths, and "B is unchanged" through the owner (AC-8.2).
 */
@TestPropertySource(properties = "spring.datasource.hikari.maximum-pool-size=1")
class RowLevelSecurityIT extends AbstractIntegrationTest {

    static final List<String> ALL_TABLES = List.of("society_member", "wing", "flat", "tenancy", "flat_link", "test_record", "person", "society");

    @Autowired JdbcTemplate appJdbc;
    @Autowired JdbcClient appClient;
    @Autowired TransactionTemplate tx;
    @Autowired SocietyProbeService probe;
    @Autowired TestRecordRepository records;
    @Autowired RlsFixture fixture;
    @Autowired MockMvc mvc;
    @PersistenceContext EntityManager em;
    final JdbcTemplate owner = OwnerJdbc.template();

    /** The one connection of this context is shared with other classes of the same pool size: start from a clean session. */
    @org.junit.jupiter.api.BeforeEach
    void cleanTheSession() {
        appJdbc.execute("reset hsp.society_id");
    }

    private long count(String table) {
        return appJdbc.queryForObject("select count(*) from " + table, Long.class);
    }

    private int pid() {
        return appJdbc.queryForObject("select pg_backend_pid()", Integer.class);
    }

    /** AC-3.1: every statement of a transaction sees the society, the first one included, through every way a transaction begins. */
    @Test
    void theSocietyIsSetForEveryStatementOfATransaction() throws Exception {
        RlsFixture.Data a = fixture.society("A");
        SocietyContext.runAs(a.societyId(), () -> {
            // @Transactional service, first statement
            assertThat(probe.societyOfTheTransaction()).isEqualTo(a.societyId());
            assertThat(probe.societyOfAReadOnlyTransaction()).isEqualTo(a.societyId());
            // TransactionTemplate: JPA, JdbcClient and JdbcTemplate on the same connection, first statement of each kind
            assertThat(tx.<UUID>execute(s -> appClient.sql("select hsp_rls.current_society()").query(UUID.class).single())).isEqualTo(a.societyId());
            assertThat(tx.<UUID>execute(s -> appJdbc.queryForObject("select hsp_rls.current_society()", UUID.class))).isEqualTo(a.societyId());
            assertThat(tx.<UUID>execute(s -> (UUID) em.createNativeQuery("select hsp_rls.current_society()", UUID.class).getSingleResult())).isEqualTo(a.societyId());
            // a Spring Data method: its own transaction
            assertThat(records.count()).isEqualTo(1);
            // and the rows of the society are what the statements see
            assertThat(tx.<Long>execute(s -> appJdbc.queryForObject("select count(*) from wing", Long.class))).isEqualTo(1L);
        });
    }

    /** AC-3.2: after commit, rollback or an exception the next statement on the same connection has no society. */
    @Test
    void afterCommitRollbackOrExceptionTheNextTransactionHasNoSociety() throws Exception {
        RlsFixture.Data a = fixture.society("A");
        int pid = SocietyContext.runAs(a.societyId(), () -> tx.execute(s -> pid()));
        assertNoSociety(pid, "after commit");
        SocietyContext.runAs(a.societyId(), () -> tx.execute(s -> {
            assertThat(count("society_member")).isPositive();
            s.setRollbackOnly();
            return null;
        }));
        assertNoSociety(pid, "after rollback");
        assertThatThrownBy(() -> SocietyContext.runAs(a.societyId(), () -> tx.execute(s -> {
            assertThat(count("wing")).isEqualTo(1);
            throw new IllegalStateException("boom");
        }))).isInstanceOf(IllegalStateException.class);
        assertNoSociety(pid, "after an exception");
        assertThatThrownBy(() -> SocietyContext.runAs(a.societyId(), () -> tx.execute(s -> appJdbc.queryForObject("select 1/0", Integer.class))))
                .isInstanceOf(org.springframework.dao.DataAccessException.class);
        assertNoSociety(pid, "after a database error");
    }

    private void assertNoSociety(int pid, String when) {
        assertThat(pid()).as("same connection " + when).isEqualTo(pid);
        assertThat(appJdbc.queryForObject("select coalesce(current_setting('hsp.society_id', true), '')", String.class)).as("setting " + when).isEmpty();
        assertThat(appJdbc.queryForObject("select hsp_rls.current_society()", UUID.class)).as("society " + when).isNull();
        for (String table : ALL_TABLES) {
            assertThat(count(table)).as(table + " " + when).isZero();
        }
    }

    /** AC-3.3 fresh connection: nothing was ever set on it. Reads give no row and no error, updates change nothing, inserts are refused. */
    @Test
    void failClosedOnAFreshConnection() throws Exception {
        RlsFixture.Data a = fixture.society("A");
        try (Connection c = DriverManager.getConnection(POSTGRES.getJdbcUrl(), TestDatabase.APP_USER, TestDatabase.APP_PASSWORD)) {
            assertFailClosed(c);
        }
        assertThat(OwnerJdbc.template().queryForObject("select count(*) from wing where society_id = ?", Long.class, a.societyId())).isEqualTo(1);
    }

    /** AC-3.3 reused connection: the pool connection after a bound transaction. */
    @Test
    void failClosedOnAReusedConnection() throws Exception {
        RlsFixture.Data a = fixture.society("A");
        SocietyContext.runAs(a.societyId(), () -> tx.execute(s -> count("wing")));
        appJdbc.execute((Connection c) -> {
            try {
                assertFailClosed(c);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            return null;
        });
        // also inside a transaction that has NO society in its context
        tx.executeWithoutResult(s -> {
            for (String table : ALL_TABLES) {
                assertThat(count(table)).as(table).isZero();
            }
            assertThat(appJdbc.update("update wing set updated_by = 'x'")).isZero();
        });
    }

    private static void assertFailClosed(Connection c) throws Exception {
        try (Statement st = c.createStatement()) {
            for (String table : ALL_TABLES) {
                try (ResultSet rs = st.executeQuery("select count(*) from " + table)) {
                    rs.next();
                    assertThat(rs.getLong(1)).as(table).isZero();
                }
            }
            assertThat(st.executeUpdate("update wing set updated_by = 'hijack'")).isZero();
            assertThat(st.executeUpdate("update person set name = 'hijack'")).isZero();
            assertThat(st.executeUpdate("update society set name = 'hijack'")).isZero();
            assertThatThrownBy(() -> st.executeUpdate("insert into wing (id, society_id, created_at, created_by, updated_at, updated_by, code) values (gen_random_uuid(), gen_random_uuid(), now(), 'x', now(), 'x', 'Z')"))
                    .hasStackTraceContaining("row-level security");
            assertThatThrownBy(() -> st.executeUpdate("insert into person (id, created_at, created_by, updated_at, updated_by, name, mobile, email) values (gen_random_uuid(), now(), 'x', now(), 'x', 'Nobody', '+919000000999', 't9000000999@example.in')"))
                    .hasStackTraceContaining("row-level security");
        }
    }

    /** AC-3.4: a statement outside any transaction has no society, even when the thread has one: the answer is no rows. */
    @Test
    void anAutoCommitStatementSeesNoRows() throws Exception {
        RlsFixture.Data a = fixture.society("A");
        SocietyContext.runAs(a.societyId(), () -> {
            for (String table : ALL_TABLES) {
                assertThat(count(table)).as(table).isZero();
            }
            assertThat(appClient.sql("select count(*) from wing").query(Long.class).single()).isZero();
        });
        assertThat(OwnerJdbc.template().queryForObject("select count(*) from wing where society_id = ?", Long.class, a.societyId())).isEqualTo(1);
    }

    /** AC-3.5: platform work and no society at all see no row of any protected table. */
    @Test
    void platformAndNoSocietySeeNoRows() throws Exception {
        fixture.society("A");
        for (UUID context : new UUID[] {SocietyContext.PLATFORM, SocietyContext.NO_SOCIETY, null}) {
            Runnable check = () -> tx.executeWithoutResult(s -> {
                for (String table : ALL_TABLES) {
                    assertThat(count(table)).as(table + " for " + context).isZero();
                }
            });
            if (context == null) {
                check.run();
            } else {
                SocietyContext.runAs(context, check);
            }
        }
    }

    /** AC-3.7: two requests of two societies one after the other on the one connection see only their own people and flats. */
    @Test
    void twoRequestsInARowOnOneConnectionSeeOnlyTheirSociety() throws Exception {
        RlsFixture.Data a = fixture.society("A");
        RlsFixture.Data b = fixture.society("B");
        for (RlsFixture.Data who : List.of(a, b, a, b)) {
            RlsFixture.Data other = who == a ? b : a;
            String people = mvc.perform(get("/api/v1/people").header("Authorization", who.admin().bearer())).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertThat(people).contains(who.tenantMemberId().toString()).doesNotContain(other.tenantMemberId().toString())
                    .doesNotContain(other.admin().member().getId().toString());
            mvc.perform(get("/api/v1/flats").header("Authorization", who.admin().bearer())).andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].id").value(who.row("flat").toString()));
        }
    }

    /** AC-4.2 */
    @ParameterizedTest
    @ValueSource(strings = {"society_member", "wing", "flat", "tenancy", "flat_link", "test_record"})
    void aNativeSelectSeesOnlyTheOwnSociety(String table) throws Exception {
        RlsFixture.Data a = fixture.society("A");
        RlsFixture.Data b = fixture.society("B");
        SocietyContext.runAs(a.societyId(), () -> tx.executeWithoutResult(s -> {
            @SuppressWarnings("unchecked")
            List<Object> societies = em.createNativeQuery("select distinct society_id from " + table).getResultList();
            assertThat(societies).hasSize(1);
            assertThat(String.valueOf(societies.get(0))).isEqualTo(a.societyId().toString());
            assertThat(em.createNativeQuery("select id from " + table + " where id = :id").setParameter("id", b.row(table)).getResultList()).isEmpty();
            assertThat(appJdbc.queryForList("select id from " + table + " where society_id = ?", b.societyId())).isEmpty();
        }));
        assertThat(owner.queryForObject("select count(*) from " + table + " where id = ?", Long.class, b.row(table))).isEqualTo(1);
    }

    /** AC-4.3 */
    @ParameterizedTest
    @ValueSource(strings = {"society_member", "wing", "flat", "tenancy", "flat_link", "test_record"})
    void nativeWritesCannotReachAnotherSociety(String table) throws Exception {
        RlsFixture.Data a = fixture.society("A");
        RlsFixture.Data b = fixture.society("B");
        UUID idOfB = b.row(table);
        UUID idOfA = a.row(table);
        // update of a row of B: no row
        Integer updated = SocietyContext.runAs(a.societyId(), () -> tx.<Integer>execute(s -> appJdbc.update("update " + table + " set updated_by = 'hijack' where id = ?", idOfB)));
        assertThat(updated).isZero();
        // delete of a row of B: refused by the privilege (stronger than 0 rows, R-3) or 0 rows on the test table
        assertThatDeleteRefusedOrNothing(a.societyId(), table, idOfB);
        // moving an own row into B is refused by the WITH CHECK
        assertThatThrownBy(() -> SocietyContext.runAs(a.societyId(), () -> tx.<Integer>execute(s -> appJdbc.update(
                "update " + table + " set society_id = ? where id = ?", b.societyId(), idOfA))))
                .hasStackTraceContaining("row-level security");
        // inserting a row for B is refused (test table and wing: the columns are known)
        if (table.equals("test_record")) {
            assertThatThrownBy(() -> SocietyContext.runAs(a.societyId(), () -> tx.<Integer>execute(s -> appJdbc.update(
                    "insert into test_record (id, society_id, created_at, created_by, updated_at, updated_by, name, amount) values (gen_random_uuid(), ?, now(), 'x', now(), 'x', 'n', 1)", b.societyId()))))
                    .hasStackTraceContaining("row-level security");
        }
        if (table.equals("wing")) {
            assertThatThrownBy(() -> SocietyContext.runAs(a.societyId(), () -> tx.<Integer>execute(s -> appJdbc.update(
                    "insert into wing (id, society_id, created_at, created_by, updated_at, updated_by, code) values (gen_random_uuid(), ?, now(), 'x', now(), 'x', 'Q')", b.societyId()))))
                    .hasStackTraceContaining("row-level security");
        }
        // B is unchanged (read through the owner: "the other society did not change", never "isolation holds")
        assertThat(owner.queryForObject("select updated_by from " + table + " where id = ?", String.class, idOfB)).isNotEqualTo("hijack");
        assertThat(owner.queryForObject("select society_id from " + table + " where id = ?", UUID.class, idOfB)).isEqualTo(b.societyId());
        assertThat(owner.queryForObject("select society_id from " + table + " where id = ?", UUID.class, idOfA)).isEqualTo(a.societyId());
    }

    private void assertThatDeleteRefusedOrNothing(UUID society, String table, UUID id) {
        try {
            Integer deleted = SocietyContext.runAs(society, () -> tx.<Integer>execute(s -> appJdbc.update("delete from " + table + " where id = ?", id)));
            assertThat(deleted).isZero();
        } catch (org.springframework.dao.DataAccessException e) {
            assertThat(org.springframework.core.NestedExceptionUtils.getMostSpecificCause(e).getMessage()).contains("permission denied");
        }
    }
}
