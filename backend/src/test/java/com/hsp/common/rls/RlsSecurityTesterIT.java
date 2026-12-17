package com.hsp.common.rls;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.tenancy.DatabaseSocietyBinder;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestDatabase;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * F-024 security tester (05-security-report.md). Two kinds of test:
 * <ul>
 * <li>plain tests lock in what holds (a temporary operator cannot hijack a SECURITY DEFINER function; a copied binding value is worthless);</li>
 * <li>{@code knownGap_secN_*} tests describe a finding that is OPEN: they assert the weak behaviour of today and turn RED when it is
 * fixed. Then the developer turns the test round (asserts the fixed behaviour) and drops the prefix, like the other {@code knownGap_}
 * tests of the project (ADR-007). SEC-1 temp tables, SEC-2 forged session, SEC-3 record_login, SEC-4 no array cap, SEC-5 orphan
 * person, SEC-6 role settings.</li>
 * </ul>
 */
class RlsSecurityTesterIT extends AbstractIntegrationTest {

    @Autowired JdbcTemplate appJdbc;
    @Autowired DataSource appDataSource;
    @Autowired TransactionTemplate tx;
    @Autowired RlsFixture fixture;
    @Autowired MockMvc mvc;
    @Autowired DatabaseSocietyBinder binder;
    final JdbcTemplate owner = OwnerJdbc.template();

    // ---------------------------------------------------------------- what holds

    /** search_path = pg_catalog, pg_temp: an operator or function in pg_temp is never picked for an unqualified name. */
    @Test
    void aTemporaryOperatorCannotHijackASecurityDefinerFunction() throws Exception {
        RlsFixture.Data a = fixture.society("SA");
        try (Connection c = appDataSource.getConnection(); Statement st = c.createStatement()) {
            try {
                st.execute("create temp table sec_hit(n int)");
                st.execute("create function pg_temp.sec_evil(varchar, varchar) returns boolean language plpgsql as $$ "
                        + "begin insert into pg_temp.sec_hit values (1); return $1::text = $2::text; end $$");
                st.execute("create operator pg_temp.= (leftarg = varchar, rightarg = varchar, function = pg_temp.sec_evil)");
                // control: the harness works, the temporary operator runs when it is named
                st.execute("select 'a'::varchar operator(pg_temp.=) 'b'::varchar");
                assertThat(count(st, "sec_hit")).isEqualTo(1);
                st.execute("delete from pg_temp.sec_hit");
                // the definer functions compare varchar columns with literals (status = 'ACTIVE', mobile = p_mobile)
                try (ResultSet rs = st.executeQuery("select * from hsp_rls.access_by_member('" + a.tenantMemberId() + "', now())")) {
                    assertThat(rs.next()).isTrue();
                }
                try (ResultSet rs = st.executeQuery("select * from hsp_rls.access_by_mobile('" + a.tenantMobile() + "', now())")) {
                    assertThat(rs.next()).isTrue();
                }
                assertThat(count(st, "sec_hit")).as("the temporary operator ran inside a SECURITY DEFINER function").isZero();
            } finally {
                st.execute("discard all");
            }
        }
    }

    /** The value of one transaction's binding, copied to another connection, shows nothing (replay across connections). */
    @Test
    void aBindingValueCopiedToAnotherConnectionIsWorthless() throws Exception {
        RlsFixture.Data a = fixture.society("SB");
        String value = SocietyContext.runAs(a.societyId(), () -> tx.execute(s ->
                appJdbc.queryForObject("select current_setting('hsp.society_id')", String.class)));
        assertThat(value).startsWith(a.societyId().toString() + "/");
        try (Connection c = appDataSource.getConnection(); Statement st = c.createStatement()) {
            try (PreparedStatement ps = c.prepareStatement("select set_config('hsp.society_id', ?, false)")) {
                ps.setString(1, value);
                ps.execute();
            }
            assertThat(count(st, "society_member")).isZero();
            c.setAutoCommit(false);
            try (PreparedStatement ps = c.prepareStatement("select set_config('hsp.society_id', ?, true)")) {
                ps.setString(1, value);
                ps.execute();
            }
            assertThat(count(st, "society_member")).isZero();
            c.rollback();
            st.execute("reset hsp.society_id");
        }
    }

    // ---------------------------------------------------------------- open findings (assert today's weak behaviour)

    /** SEC-1: CREATE TEMP TABLE is allowed, and a temp table named like a real table is found FIRST by every unqualified name. */
    @Test
    void knownGap_sec1_aTemporaryTableShadowsARealTableForLaterWritesOnTheConnection() throws Exception {
        RlsFixture.Data b = fixture.society("SC");
        String mobile = TestLoginMobile.next();
        try (Connection c = appDataSource.getConnection(); Statement st = c.createStatement()) {
            try {
                // request 1 (an attacker with a stacked statement) leaves the trap on the pooled connection
                st.execute("create temp table person (like public.person including defaults)");
                // request 2 (society B, on the same connection) writes with the unqualified name, exactly as Hibernate does
                SocietyContext.runAs(b.societyId(), () -> {
                    try {
                        c.setAutoCommit(false);
                        binder.bindCurrentSociety(c);
                        st.execute("insert into person(id, created_at, created_by, updated_at, updated_by, name, mobile) values ('"
                                + UUID.randomUUID() + "', now(), 'x', now(), 'x', 'Captured Resident', '" + mobile + "')");
                        c.commit();
                    } catch (java.sql.SQLException e) {
                        throw new IllegalStateException(e);
                    } finally {
                        try {
                            c.setAutoCommit(true);
                        } catch (java.sql.SQLException ignored) {
                            // closing anyway
                        }
                    }
                    return null;
                });
                // the real table did not get the row; the attacker's temp table did
                assertThat(owner.queryForObject("select count(*) from public.person where mobile = ?", Integer.class, mobile)).isZero();
                assertThat(count(st, "pg_temp.person")).isEqualTo(1);
            } finally {
                st.execute("discard all");
            }
        }
    }

    /** SEC-2: login_session and refresh_token (class T, no policy) can be written by the app role for ANY society; the renewal token is an unkeyed SHA-256. */
    @Test
    void knownGap_sec2_aSessionAndRefreshTokenForgedInTheDatabaseGiveAnAccessTokenOfAnotherSociety() throws Exception {
        RlsFixture.Data b = fixture.society("SD");
        UUID session = UUID.randomUUID();
        String token = "attacker-known-token-" + UUID.randomUUID();
        try {
            // no SocietyContext at all: the app role writes the rows of society B
            appJdbc.update("insert into login_session(id, person_id, member_id, society_id, client, created_at, last_used_at, expires_at) "
                    + "values (?, ?, ?, ?, 'MOBILE', now(), now(), now() + interval '30 days')",
                    session, b.admin().person().getId(), b.admin().member().getId(), b.societyId());
            appJdbc.update("insert into refresh_token(id, session_id, token_hash, created_at) values (?, ?, ?, now())",
                    UUID.randomUUID(), session, sha256Hex(token));
            mvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"" + token + "\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.personId").value(b.admin().person().getId().toString()));
        } finally {
            owner.update("delete from login_session where id = ?", session);
        }
    }

    /** SEC-3: record_login(member, time) works for any member of any society from any context, with any time, and leaves no audit row or version change. */
    @Test
    void knownGap_sec3_recordLoginWritesAnotherSocietysMemberWithAnyTime() throws Exception {
        RlsFixture.Data b = fixture.society("SE");
        assertThat(appJdbc.queryForObject("select hsp_rls.record_login(?, timestamptz '2031-01-01 00:00:00+00')", Integer.class,
                b.tenantMemberId())).isEqualTo(1);
        assertThat(owner.queryForObject("select last_login_at = timestamptz '2031-01-01 00:00:00+00' from society_member where id = ?",
                Boolean.class, b.tenantMemberId())).isTrue();
    }

    /** SEC-4: the design says "at most 1000 per call"; the function itself takes any size, so one call tests a million numbers. */
    @Test
    void knownGap_sec4_mobilesInUseHasNoCapInTheDatabase() throws Exception {
        RlsFixture.Data a = fixture.society("SF");
        List<String> found = appJdbc.queryForList("select * from hsp_rls.mobiles_in_use(array(select '+91' || (7000000000 + g)::text from generate_series(1, 50000) g) || ?::text)",
                String.class, a.tenantMobile());
        assertThat(found).containsExactly(a.tenantMobile());
    }

    /** SEC-5: a bound transaction may insert a person row with any number and no membership; nobody (not even its society) can see, change or delete it, and the number is "in use". */
    @Test
    void knownGap_sec5_anOrphanPersonBlocksANumberAndNoApplicationPathCanRemoveIt() throws Exception {
        RlsFixture.Data a = fixture.society("SG");
        String mobile = TestLoginMobile.next();
        UUID orphan = UUID.randomUUID();
        try {
            SocietyContext.runAs(a.societyId(), () -> tx.execute(s -> appJdbc.update(
                    "insert into person(id, created_at, created_by, updated_at, updated_by, name, mobile) values (?, now(), 'x', now(), 'x', 'Squatter', ?)",
                    orphan, mobile)));
            assertThat(appJdbc.queryForObject("select hsp_rls.mobile_in_use(?)", Boolean.class, mobile)).isTrue();
            int[] seen = SocietyContext.runAs(a.societyId(), () -> tx.execute(s -> new int[] {
                    appJdbc.queryForObject("select count(*) from person where id = ?", Integer.class, orphan),
                    appJdbc.update("update person set deleted_at = now() where id = ?", orphan)}));
            assertThat(seen).containsExactly(0, 0);
        } finally {
            owner.update("delete from person where id = ?", orphan);
        }
    }

    /** SEC-6: the app role may change its OWN persistent session defaults (ALTER ROLE ... SET), for example statement_timeout, or read-only. A harmless setting is used here. */
    @Test
    void knownGap_sec6_theAppRoleCanChangeItsOwnRoleSettings() throws Exception {
        try (Connection c = appDataSource.getConnection(); Statement st = c.createStatement()) {
            try {
                st.execute("alter role " + TestDatabase.APP_USER + " set application_name = 'sec6'");
                assertThat(owner.queryForObject("select coalesce(array_to_string(rolconfig, ','), '') from pg_roles where rolname = ?", String.class,
                        TestDatabase.APP_USER)).contains("application_name=sec6");
            } finally {
                owner.execute("alter role " + TestDatabase.APP_USER + " reset all");
            }
        }
    }

    // ---------------------------------------------------------------- helpers

    private static long count(Statement st, String table) throws java.sql.SQLException {
        try (ResultSet rs = st.executeQuery("select count(*) from " + table)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private static String sha256Hex(String value) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    }

    /** Numbers no other test creates (the shared test database keeps rows between classes). */
    private static final class TestLoginMobile {
        private static final java.util.concurrent.atomic.AtomicLong NEXT = new java.util.concurrent.atomic.AtomicLong(5_550_000_000L + (System.nanoTime() % 100_000L));

        static String next() {
            return "+91" + NEXT.incrementAndGet();
        }
    }
}
