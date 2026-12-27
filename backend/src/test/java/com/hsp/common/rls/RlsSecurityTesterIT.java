package com.hsp.common.rls;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.auth.dto.ClientType;
import com.hsp.auth.service.SessionService;
import com.hsp.people.store.AccessDirectory;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.DatabaseSocietyBinder;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestDatabase;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPeople;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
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
 * tests of the project (ADR-007). SEC-3, SEC-4 and SEC-6 are turned round by F-004 slice 0, SEC-5 by V34 (B-028).</li>
 * </ul>
 */
class RlsSecurityTesterIT extends AbstractIntegrationTest {

    @Autowired JdbcTemplate appJdbc;
    @Autowired DataSource appDataSource;
    @Autowired TransactionTemplate tx;
    @Autowired RlsFixture fixture;
    @Autowired TestLogin login;
    @Autowired MockMvc mvc;
    @Autowired com.hsp.auth.service.SessionService sessionService;
    @Autowired com.hsp.auth.service.HmacHasher hasher;
    @Autowired DatabaseSocietyBinder binder;
    final JdbcTemplate owner = OwnerJdbc.template();

    // ---------------------------------------------------------------- what holds

    /** SEC-1 (was: a temporary operator cannot hijack a definer function): without TEMP the app role cannot make anything in pg_temp. */
    @Test
    void theAppRoleCannotCreateObjectsInTheTemporarySchema() throws Exception {
        try (Connection c = appDataSource.getConnection(); Statement st = c.createStatement()) {
            for (String sql : List.of("create temp table sec_hit(n int)",
                    "create function pg_temp.sec_evil(varchar, varchar) returns boolean language sql as 'select true'")) {
                assertThatThrownBy(() -> st.execute(sql)).isInstanceOfSatisfying(java.sql.SQLException.class,
                        e -> assertThat(e.getSQLState()).isEqualTo("42501"));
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

    /** SEC-1 (turned round): the app role has no TEMP privilege, so no temporary table can shadow a real one on a pooled connection. */
    @Test
    void sec1_aTemporaryTableCannotBeCreatedAndTheRealTableGetsTheRow() throws Exception {
        RlsFixture.Data b = fixture.society("SC");
        String mobile = TestLoginMobile.next();
        try (Connection c = appDataSource.getConnection(); Statement st = c.createStatement()) {
            assertThatThrownBy(() -> st.execute("create temp table person (like public.person including defaults)"))
                    .isInstanceOfSatisfying(java.sql.SQLException.class, e -> assertThat(e.getSQLState()).isEqualTo("42501"))
                    .hasMessageContaining("permission denied to create temporary tables");
            // society B writes with the unqualified name, exactly as Hibernate does: the real table gets the row
            SocietyContext.runAs(b.societyId(), () -> {
                try {
                    c.setAutoCommit(false);
                    binder.bindCurrentSociety(c);
                    UUID person = UUID.randomUUID();
                    st.execute("insert into person(id, created_at, created_by, updated_at, updated_by, name, mobile, email) values ('"
                            + person + "', now(), 'x', now(), 'x', 'Real Resident', '" + mobile + "', '" + TestPeople.emailOf(mobile) + "')");
                    st.execute("insert into society_member (id, society_id, created_at, created_by, updated_at, updated_by, person_id, roles, status, invited_at) values (gen_random_uuid(), '" + b.societyId() + "', now(), 'x', now(), 'x', '" + person + "', '{OWNER}', 'ACTIVE', now())");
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
            assertThat(owner.queryForObject("select count(*) from public.person where mobile = ?", Integer.class, mobile)).isEqualTo(1);
            owner.update("delete from society_member where person_id = (select id from person where mobile = ?)", mobile);
            owner.update("delete from person where mobile = ?", mobile);
        }
    }

    /** SEC-1: the privilege is gone for PUBLIC and for the role, on the database of the tests (V13 did it). */
    @Test
    void sec1_theAppRoleHasNoTempPrivilegeOnTheDatabase() {
        assertThat(owner.queryForObject("select has_database_privilege(?, current_database(), 'TEMP')", Boolean.class, TestDatabase.APP_USER)).isFalse();
        assertThat(owner.queryForObject("select count(*) from pg_database d, aclexplode(d.datacl) a where d.datname = current_database() "
                + "and a.privilege_type = 'TEMPORARY' and a.grantee = 0", Integer.class)).isZero();
    }

    private static final String REFRESH = "/api/v1/auth/refresh";

    private org.springframework.test.web.servlet.ResultActions refresh(String token) throws Exception {
        return mvc.perform(post(REFRESH).contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"" + token + "\"}"));
    }

    /** What a refusal looks like: an unknown token. Every SEC-2 refusal must give the same status and body. */
    private String unknownTokenAnswer() throws Exception {
        var r = refresh("unknown-" + UUID.randomUUID()).andReturn().getResponse();
        return answer(r);
    }

    private static String answer(org.springframework.mock.web.MockHttpServletResponse r) throws Exception {
        return r.getStatus() + " " + r.getContentAsString().replaceAll("\"requestId\":\"[^\"]*\"", "");
    }

    private void assertRefused(String token) throws Exception {
        var r = refresh(token).andReturn().getResponse();
        assertThat(answer(r)).isEqualTo(unknownTokenAnswer());
        assertThat(r.getStatus()).isIn(400, 401);
    }

    /** A real session of the attacker (society A), as a login would make it: the sealed rows. */
    private SessionService.IssuedSession attackerSession(RlsFixture.Data a) {
        return tx.execute(s -> sessionService.create(new AccessDirectory.Access(a.admin().person().getId(), a.admin().member().getId(),
                a.societyId(), java.util.Set.of(), com.hsp.people.entity.MemberStatus.ACTIVE), ClientType.MOBILE));
    }

    /** SEC-2 (a, turned round): session and token rows written by the app role for society B get the refusal of an unknown token. */
    @Test
    void sec2a_aSessionAndRefreshTokenForgedInTheDatabaseAreRefused() throws Exception {
        RlsFixture.Data b = fixture.society("SD");
        UUID session = UUID.randomUUID();
        String token = "attacker-known-token-" + UUID.randomUUID();
        try {
            appJdbc.update("insert into login_session(id, person_id, member_id, society_id, client, created_at, last_used_at, expires_at) "
                    + "values (?, ?, ?, ?, 'MOBILE', now(), now(), now() + interval '30 days')",
                    session, b.admin().person().getId(), b.admin().member().getId(), b.societyId());
            // the attacker knows the token and the old unkeyed hash, and has no key: every stored form he can write is refused
            for (String hash : List.of(sha256Hex(token), hasher.hash(token).replace('a', 'b'), "x")) {
                owner.update("delete from refresh_token where session_id = ?", session);
                appJdbc.update("insert into refresh_token(id, session_id, token_hash, created_at) values (?, ?, ?, now())", UUID.randomUUID(), session, hash);
                assertRefused(token);
            }
            // even a seal copied from another row does not help: it is bound to the identity
            owner.update("delete from refresh_token where session_id = ?", session);
            appJdbc.update("insert into refresh_token(id, session_id, token_hash, seal, created_at) values (?, ?, ?, ?, now())",
                    UUID.randomUUID(), session, hasher.hash(token), hasher.hash("anything"));
            assertRefused(token);
        } finally {
            owner.update("delete from login_session where id = ?", session);
        }
    }

    /** SEC-2 (b): the attacker's own valid token row is pointed at an existing session of society B: refused, nothing for B. */
    @Test
    void sec2b_anOwnValidTokenPointedAtAnotherSocietysSessionIsRefused() throws Exception {
        RlsFixture.Data a = fixture.society("SH");
        RlsFixture.Data b = fixture.society("SI");
        SessionService.IssuedSession own = attackerSession(a);
        SessionService.IssuedSession victim = tx.execute(s -> sessionService.create(new AccessDirectory.Access(b.admin().person().getId(),
                b.admin().member().getId(), b.societyId(), java.util.Set.of(), com.hsp.people.entity.MemberStatus.ACTIVE), ClientType.MOBILE));
        try {
            appJdbc.update("update refresh_token set session_id = ? where token_hash = ?", victim.sessionId(), hasher.hash(own.refreshToken()));
            assertRefused(own.refreshToken());
            assertThat(owner.queryForObject("select count(*) from refresh_token where session_id = ? and used_at is not null", Integer.class,
                    victim.sessionId())).isZero();
        } finally {
            owner.update("delete from login_session where id in (?, ?)", own.sessionId(), victim.sessionId());
        }
    }

    /** SEC-2 (c): the attacker's own session row is changed to B's person, member and society: renewal refused, his access token does not act as B. */
    @Test
    void sec2c_anOwnSessionRowChangedToAnotherSocietyIsRefusedAndDoesNotActAsIt() throws Exception {
        RlsFixture.Data a = fixture.society("SJ");
        RlsFixture.Data b = fixture.society("SK");
        SessionService.IssuedSession own = attackerSession(a);
        try {
            // control: before the change the renewal works
            assertThat(owner.queryForObject("select seal is not null from login_session where id = ?", Boolean.class, own.sessionId())).isTrue();
            appJdbc.update("update login_session set person_id = ?, member_id = ?, society_id = ? where id = ?",
                    b.admin().person().getId(), b.admin().member().getId(), b.societyId(), own.sessionId());
            assertRefused(own.refreshToken());
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/me")
                    .header("Authorization", "Bearer " + own.accessToken())).andExpect(status().isUnauthorized());
        } finally {
            owner.update("delete from login_session where id = ?", own.sessionId());
        }
    }

    /** Control of the three tests above: an untouched session renews. */
    @Test
    void sec2_anUntouchedSessionStillRenews() throws Exception {
        RlsFixture.Data a = fixture.society("SL");
        SessionService.IssuedSession own = attackerSession(a);
        try {
            refresh(own.refreshToken()).andExpect(status().isOk()).andExpect(jsonPath("$.personId").value(a.admin().person().getId().toString()));
        } finally {
            owner.update("delete from login_session where id = ?", own.sessionId());
        }
    }

    /** SEC-3 (turned round, B-026): record_login takes no time, uses the database's own time and changes only ACTIVE or INVITED members. */
    @Test
    void sec3_recordLoginTakesNoTimeAndChangesOnlyActiveOrInvitedMembers() throws Exception {
        RlsFixture.Data b = fixture.society("SE");
        assertThatThrownBy(() -> appJdbc.queryForObject("select hsp_rls.record_login(?, timestamptz '2031-01-01 00:00:00+00')", Integer.class,
                b.tenantMemberId())).isInstanceOfSatisfying(org.springframework.dao.DataAccessException.class,
                        e -> assertThat(sqlState(e)).isEqualTo("42883"));
        // ACTIVE: one row, the time is the database's own
        assertThat(appJdbc.queryForObject("select hsp_rls.record_login(?)", Integer.class, b.tenantMemberId())).isEqualTo(1);
        assertThat(owner.queryForObject("select abs(extract(epoch from (now() - last_login_at))) < 5 from society_member where id = ?",
                Boolean.class, b.tenantMemberId())).isTrue();
        // DEACTIVATED: nothing changes
        owner.update("update society_member set status = 'DEACTIVATED', last_login_at = null where id = ?", b.tenantMemberId());
        try {
            assertThat(appJdbc.queryForObject("select hsp_rls.record_login(?)", Integer.class, b.tenantMemberId())).isZero();
            assertThat(owner.queryForObject("select last_login_at is null from society_member where id = ?", Boolean.class, b.tenantMemberId())).isTrue();
        } finally {
            owner.update("update society_member set status = 'ACTIVE' where id = ?", b.tenantMemberId());
        }
    }

    private static String sqlState(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof java.sql.SQLException sql) {
                return sql.getSQLState();
            }
        }
        return null;
    }

    /** SEC-4 (turned round, B-027): the database refuses more than 1000 numbers per call; 1000 work. */
    @Test
    void sec4_mobilesInUseRefusesMoreThan1000Numbers() throws Exception {
        RlsFixture.Data a = fixture.society("SF");
        List<String> found = appJdbc.queryForList("select * from hsp_rls.mobiles_in_use(array(select '+91' || (7000000000 + g)::text from generate_series(1, 999) g) || ?::text)",
                String.class, a.tenantMobile());
        assertThat(found).containsExactly(a.tenantMobile());
        assertThatThrownBy(() -> appJdbc.queryForList("select * from hsp_rls.mobiles_in_use(array(select '+91' || (7000000000 + g)::text from generate_series(1, 1000) g) || ?::text)",
                String.class, a.tenantMobile())).isInstanceOfSatisfying(org.springframework.dao.DataAccessException.class,
                        e -> assertThat(sqlState(e)).isEqualTo("22023"));
    }

    /** SEC-5 (turned round, B-028): the commit of a person without a membership is refused, for the application and for the owner, so no number is blocked; the number can be invited. */
    @Test
    void sec5_aPersonWithoutAMembershipIsRefusedAtTheCommitAndTheNumberStaysFree() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String mobile = TestLogin.randomMobile().e164();
        String insert = "insert into person(id, created_at, created_by, updated_at, updated_by, name, mobile, email) values (?, now(), 'x', now(), 'x', 'Squatter', ?, ?)";
        int[] written = new int[1];
        assertThatThrownBy(() -> SocietyContext.runAs(admin.society().getId(), () -> tx.execute(s -> written[0] = appJdbc.update(insert, UUID.randomUUID(), mobile, TestPeople.emailOf(mobile)))))
                .hasStackTraceContaining("ck_person_has_member").satisfies(e -> assertThat(trace(e)).doesNotContain(mobile.substring(3)).doesNotContain("Squatter"));
        assertThat(written).as("the insert itself is not refused, the commit is").containsExactly(1);
        assertThatThrownBy(() -> owner.update(insert, UUID.randomUUID(), mobile, TestPeople.emailOf(mobile))).hasStackTraceContaining("ck_person_has_member");
        assertThat(owner.queryForObject("select count(*) from person where mobile = ?", Integer.class, mobile)).isZero();
        assertThat(appJdbc.queryForObject("select hsp_rls.mobile_in_use(?)", Boolean.class, mobile)).isFalse();

        mvc.perform(post("/api/v1/people").header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"New Person\"," + TestPeople.emailField(mobile) + "\"mobile\":\"" + mobile + "\",\"roles\":[\"COMMITTEE_MEMBER\"]}")).andExpect(status().isCreated());
        assertThat(appJdbc.queryForObject("select hsp_rls.mobile_in_use(?)", Boolean.class, mobile)).isTrue();
    }

    private static String trace(Throwable e) {
        java.io.StringWriter out = new java.io.StringWriter();
        e.printStackTrace(new java.io.PrintWriter(out));
        return out.toString();
    }

    /** SEC-6 (B-029): the app role can still change its own role settings, but a start is refused while it has any (all databases or this one). */
    @Test
    void sec6_aStartIsRefusedWhileTheAppRoleHasOwnSettings() throws Exception {
        com.hsp.common.tenancy.DatabaseRoleCheck check = new com.hsp.common.tenancy.DatabaseRoleCheck();
        check.afterMigration(appDataSource); // control: clean
        String db = owner.queryForObject("select current_database()", String.class);
        for (String scope : List.of("", " in database " + db)) {
            try (Connection c = appDataSource.getConnection(); Statement st = c.createStatement()) {
                st.execute("alter role " + TestDatabase.APP_USER + scope + " set application_name = 'sec6'");
                assertThatThrownBy(() -> check.afterMigration(appDataSource)).isInstanceOf(IllegalStateException.class)
                        .hasMessageContaining("persistent settings").hasMessageContaining("RESET ALL")
                        .hasMessageNotContaining("password=").hasMessageNotContaining("sec6");
                assertThatThrownBy(() -> check.beforeMigration(appDataSource, "hsp")).isInstanceOf(IllegalStateException.class)
                        .hasMessageContaining("persistent settings");
            } finally {
                owner.execute("alter role " + TestDatabase.APP_USER + " reset all");
                owner.execute("alter role " + TestDatabase.APP_USER + " in database " + db + " reset all");
            }
        }
        check.afterMigration(appDataSource);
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
