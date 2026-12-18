package com.hsp.auth;

import com.hsp.common.testsupport.OwnerJdbc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.AuthApi;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.RecordingLoginCodeSender;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.people.entity.MemberStatus;
import com.hsp.society.entity.Society;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * US-2: renewal (AC-2.1, 2.2, 2.6, 2.8), logout (AC-2.4, 2.5) and the limits of BR-8. Time moves with the application
 * Clock, so the 30-second reuse window and the 7, 30 and 90 day limits are tested without waiting.
 */
@ExtendWith(OutputCaptureExtension.class)
class RefreshAndLogoutIT extends AbstractIntegrationTest {

    private static final String ORIGIN = "http://localhost:3000";

    @Autowired AuthApi api;
    @Autowired com.hsp.auth.service.HmacHasher hasher;
    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired RecordingLoginCodeSender sender;
    @Autowired MutableClock clock;
    JdbcTemplate jdbc = OwnerJdbc.template();

    private Society society;

    @BeforeEach
    void setUp() {
        society = login.society();
    }

    @AfterEach
    void reset() {
        clock.reset();
    }

    /** What a client holds after a login. */
    private record Tokens(MobileNumber mobile, String access, String refresh, String sessionId) {}

    private Tokens loginFlow(MobileNumber m, String client) throws Exception {
        api.requestCode(m, TestLogin.randomAddress()).andExpect(status().isAccepted());
        MvcResult r = api.login(m, sender.lastCode(m).orElseThrow(), client).andExpect(status().isOk()).andReturn();
        String access = JsonPath.read(r.getResponse().getContentAsString(), "$.accessToken");
        String refresh = client.equals("WEB") ? cookieValue(r) : JsonPath.read(r.getResponse().getContentAsString(), "$.refreshToken");
        String sid = jdbc.queryForObject("select s.id::text from login_session s join person p on p.id = s.person_id where p.mobile = ? order by s.created_at desc limit 1",
                String.class, m.e164());
        return new Tokens(m, access, refresh, sid);
    }

    private Tokens newPerson(String client) throws Exception {
        MobileNumber m = TestLogin.randomMobile();
        login.member(society, m, "Asha Test", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        return loginFlow(m, client);
    }

    private static String cookieValue(MvcResult r) {
        String header = r.getResponse().getHeader("Set-Cookie");
        assertThat(header).startsWith("hsp_refresh=");
        return header.substring("hsp_refresh=".length(), header.indexOf(';'));
    }

    private int whoami(String access) throws Exception {
        return mvc.perform(get("/api/v1/_probe/whoami").header("Authorization", "Bearer " + access)).andReturn().getResponse().getStatus();
    }

    @Test
    void webRenewalGivesANewAccessTokenAndANewCookieAndNoTokenInTheBody() throws Exception {
        Tokens t = newPerson("WEB");
        MvcResult r = api.refreshWithCookie(t.refresh(), ORIGIN).andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty()).andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store"))).andReturn();
        String newAccess = JsonPath.read(r.getResponse().getContentAsString(), "$.accessToken");
        assertThat(cookieValue(r)).isNotEqualTo(t.refresh());
        assertThat(r.getResponse().getHeader("Set-Cookie")).contains("HttpOnly").contains("SameSite=Strict").contains("Path=/api/v1/auth");
        assertThat(whoami(newAccess)).isEqualTo(200);
    }

    @Test
    void theCookieNeedsAnOriginFromTheAllowList() throws Exception {
        Tokens t = newPerson("WEB");
        api.refreshWithCookie(t.refresh(), null).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        api.refreshWithCookie(t.refresh(), "http://evil.example").andExpect(status().isForbidden());
        api.refreshWithCookie(t.refresh(), "null").andExpect(status().isForbidden());
        // the refused calls did not use up the token
        api.refreshWithCookie(t.refresh(), ORIGIN).andExpect(status().isOk());
    }

    @Test
    void unknownOrMissingTokensAreRefusedAndTheWebCookieIsCleared() throws Exception {
        api.refreshWithCookie("not-a-token", ORIGIN).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.containsString("Max-Age=0")));
        api.refreshWithBody("not-a-token").andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/refresh")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/refresh").contentType("application/json").content("{}")).andExpect(status().isUnauthorized());
    }

    @Test
    void aWebCookieRenewsOnlyWebSessionsAndABodyTokenOnlyMobileSessions() throws Exception {
        Tokens web = newPerson("WEB");
        Tokens mobile = newPerson("MOBILE");
        api.refreshWithBody(web.refresh()).andExpect(status().isUnauthorized());
        api.refreshWithCookie(mobile.refresh(), ORIGIN).andExpect(status().isUnauthorized());
        api.refreshWithBody(mobile.refresh()).andExpect(status().isOk()).andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(header().doesNotExist("Set-Cookie"));
    }

    /** AC-2.6 and the window of ADR-006: used again within 30 seconds is fine, later it ends the session. */
    @Test
    void aUsedTokenWorksAgainWithin30SecondsAndEndsTheSessionAfterwards() throws Exception {
        Tokens t = newPerson("MOBILE");
        api.refreshWithBody(t.refresh()).andExpect(status().isOk());
        clock.advance(Duration.ofSeconds(29));
        MvcResult second = api.refreshWithBody(t.refresh()).andExpect(status().isOk()).andReturn();
        String laterToken = JsonPath.read(second.getResponse().getContentAsString(), "$.refreshToken");
        clock.advance(Duration.ofSeconds(2));
        api.refreshWithBody(t.refresh()).andExpect(status().isUnauthorized());
        // the whole session is gone: access token and the newest renewal token are dead too
        assertThat(whoami(t.access())).isEqualTo(401);
        api.refreshWithBody(laterToken).andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForObject("select end_reason from login_session where id = ?::uuid", String.class, t.sessionId())).isEqualTo("REUSED");
        assertThat(jdbc.queryForObject("select count(*) from audit_log where action = 'SESSION_REUSED' and actor = (select person_id::text from login_session where id = ?::uuid)",
                Integer.class, t.sessionId())).isEqualTo(1);
    }

    /** FR-4 (SEC-16, design 14.4): 10 uses of one token pass, use 11 gives 429 without a cookie; the session lives. */
    @Test
    void tenUsesOfOneTokenPassAndTheEleventhGets429WithoutEndingTheSession() throws Exception {
        Tokens t = newPerson("WEB");
        String newest = null;
        for (int use = 1; use <= 10; use++) {
            MvcResult r = api.refreshWithCookie(t.refresh(), ORIGIN).andExpect(status().isOk()).andReturn();
            newest = cookieValue(r);
        }
        api.refreshWithCookie(t.refresh(), ORIGIN).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("RATE_LIMITED")).andExpect(jsonPath("$.retryAfterSeconds").value(1))
                .andExpect(header().string("Retry-After", "1")).andExpect(header().doesNotExist("Set-Cookie"));
        api.refreshWithCookie(t.refresh(), ORIGIN).andExpect(status().isTooManyRequests()).andExpect(header().doesNotExist("Set-Cookie"));
        // the session lives and the newest token still works
        assertThat(jdbc.queryForObject("select ended_at is null from login_session where id = ?::uuid", Boolean.class, t.sessionId())).isTrue();
        api.refreshWithCookie(newest, ORIGIN).andExpect(status().isOk());
        // recorded: uses 2 to 10, the first refusal once (use 11), nothing for the second refusal
        String actor = "(select person_id::text from login_session where id = ?::uuid)";
        assertThat(jdbc.queryForObject("select count(*) from audit_log where action = 'SESSION_RENEWED_AGAIN' and actor = " + actor,
                Integer.class, t.sessionId())).isEqualTo(10);
        assertThat(jdbc.queryForObject("select count(*) from audit_log where action = 'SESSION_RENEWED_AGAIN' and detail ->> 'refused' = 'true' and actor = " + actor,
                Integer.class, t.sessionId())).isEqualTo(1);
        assertThat(jdbc.queryForObject("select max((detail ->> 'use')::int) from audit_log where action = 'SESSION_RENEWED_AGAIN' and actor = " + actor,
                Integer.class, t.sessionId())).isEqualTo(11);
        // after the window one more use of the same token ends the session as before (AC-2.6)
        clock.advance(Duration.ofSeconds(31));
        api.refreshWithCookie(t.refresh(), ORIGIN).andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForObject("select end_reason from login_session where id = ?::uuid", String.class, t.sessionId())).isEqualTo("REUSED");
    }

    /** The audit row of a reuse holds the client and the number of the use, and no token. */
    @Test
    void aReuseInsideTheWindowIsRecordedWithoutAnyToken() throws Exception {
        Tokens t = newPerson("MOBILE");
        api.refreshWithBody(t.refresh()).andExpect(status().isOk());
        api.refreshWithBody(t.refresh()).andExpect(status().isOk());
        String detail = jdbc.queryForObject("select detail::text from audit_log where action = 'SESSION_RENEWED_AGAIN' and actor = "
                + "(select person_id::text from login_session where id = ?::uuid)", String.class, t.sessionId());
        assertThat(detail).contains("\"client\"").contains("MOBILE").contains("\"use\"").doesNotContain(t.refresh());
        assertThat(jdbc.queryForObject("select uses from refresh_token where token_hash = ?", Integer.class,
                hasher.hash(t.refresh()))).isEqualTo(2);
    }

    /** AC-2.2: two tabs renew at the same moment; nobody is logged out. */
    @Test
    void twoRenewalsAtTheSameMomentBothSucceedAndTheSessionLives() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 5; round++) {
                Tokens t = newPerson("WEB");
                CountDownLatch go = new CountDownLatch(1);
                List<Future<MvcResult>> both = List.of(
                        pool.submit(() -> { go.await(); return api.refreshWithCookie(t.refresh(), ORIGIN).andReturn(); }),
                        pool.submit(() -> { go.await(); return api.refreshWithCookie(t.refresh(), ORIGIN).andReturn(); }));
                go.countDown();
                MvcResult a = both.get(0).get();
                MvcResult b = both.get(1).get();
                assertThat(a.getResponse().getStatus()).isEqualTo(200);
                assertThat(b.getResponse().getStatus()).isEqualTo(200);
                assertThat(cookieValue(a)).isNotEqualTo(cookieValue(b));
                // both new cookies work (each tab keeps its own)
                api.refreshWithCookie(cookieValue(a), ORIGIN).andExpect(status().isOk());
                api.refreshWithCookie(cookieValue(b), ORIGIN).andExpect(status().isOk());
                assertThat(jdbc.queryForObject("select ended_at is null from login_session where id = ?::uuid", Boolean.class, t.sessionId())).isTrue();
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void aWebSessionEndsAfterSevenDaysWithoutUseAndAMobileSessionAfterThirty() throws Exception {
        Tokens web = newPerson("WEB");
        Tokens mobile = newPerson("MOBILE");
        clock.advance(Duration.ofDays(7).minusMinutes(1));
        api.refreshWithCookie(web.refresh(), ORIGIN).andExpect(status().isOk());
        api.refreshWithBody(mobile.refresh()).andExpect(status().isOk());
        // (the web session was used just now; the mobile one too) -> nothing is idle for 7 days from here
        clock.advance(Duration.ofDays(7).plusMinutes(1));
        Tokens web2 = newPerson("WEB");
        clock.advance(Duration.ofDays(7).plusMinutes(1));
        api.refreshWithCookie(web2.refresh(), ORIGIN).andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForObject("select end_reason from login_session where id = ?::uuid", String.class, web2.sessionId())).isEqualTo("IDLE");

        Tokens mobile2 = newPerson("MOBILE");
        clock.advance(Duration.ofDays(29));
        MvcResult ok = api.refreshWithBody(mobile2.refresh()).andExpect(status().isOk()).andReturn();
        String next = JsonPath.read(ok.getResponse().getContentAsString(), "$.refreshToken");
        clock.advance(Duration.ofDays(30).plusMinutes(1));
        api.refreshWithBody(next).andExpect(status().isUnauthorized());
    }

    @Test
    void aSessionEndsNinetyDaysAfterLoginEvenWhenUsedEveryDay_andTheCookieLifetimeShrinks() throws Exception {
        Tokens t = newPerson("WEB");
        String token = t.refresh();
        for (int day = 6; day <= 84; day += 6) {
            clock.advance(Duration.ofDays(6));
            token = cookieValue(api.refreshWithCookie(token, ORIGIN).andExpect(status().isOk()).andReturn());
        }
        // day 84: 6 days are left, and the idle limit (7 days) is longer: Max-Age is the shorter
        clock.advance(Duration.ofDays(4));
        MvcResult last = api.refreshWithCookie(token, ORIGIN).andExpect(status().isOk()).andReturn();
        java.util.regex.Matcher maxAge = java.util.regex.Pattern.compile("Max-Age=(\\d+)").matcher(last.getResponse().getHeader("Set-Cookie"));
        assertThat(maxAge.find()).isTrue();
        assertThat(Long.parseLong(maxAge.group(1))).isBetween(Duration.ofDays(2).toSeconds() - 60, Duration.ofDays(2).toSeconds());
        token = cookieValue(last);
        clock.advance(Duration.ofDays(2).plusSeconds(1));
        api.refreshWithCookie(token, ORIGIN).andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForObject("select end_reason from login_session where id = ?::uuid", String.class, t.sessionId())).isEqualTo("EXPIRED");
    }

    @Test
    void aDeactivatedPersonCannotRenew() throws Exception {
        Tokens t = newPerson("MOBILE");
        jdbc.update("update society_member set status = 'DEACTIVATED' where person_id = (select id from person where mobile = ?)", t.mobile().e164());
        api.refreshWithBody(t.refresh()).andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForObject("select end_reason from login_session where id = ?::uuid", String.class, t.sessionId())).isEqualTo("ACCESS_ENDED");
    }

    @Test
    void logoutEndsTheSessionAtOnceAndClearsTheCookie() throws Exception {
        Tokens t = newPerson("WEB");
        mvc.perform(post("/api/v1/auth/logout").header("Authorization", "Bearer " + t.access())).andExpect(status().isNoContent())
                .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("hsp_refresh="), org.hamcrest.Matchers.containsString("Max-Age=0"))));
        assertThat(whoami(t.access())).isEqualTo(401);
        api.refreshWithCookie(t.refresh(), ORIGIN).andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForObject("select end_reason from login_session where id = ?::uuid", String.class, t.sessionId())).isEqualTo("LOGOUT");
        mvc.perform(post("/api/v1/auth/logout")).andExpect(status().isUnauthorized());
    }

    @Test
    void logoutEverywhereEndsAllSessionsOfThePersonOnly() throws Exception {
        Tokens first = newPerson("WEB");
        Tokens phone = loginFlowAgain(first.mobile(), "MOBILE");
        Tokens stranger = newPerson("MOBILE");
        mvc.perform(post("/api/v1/auth/logout-all").header("Authorization", "Bearer " + first.access())).andExpect(status().isNoContent());
        assertThat(whoami(first.access())).isEqualTo(401);
        assertThat(whoami(phone.access())).isEqualTo(401);
        api.refreshWithBody(phone.refresh()).andExpect(status().isUnauthorized());
        assertThat(whoami(stranger.access())).isEqualTo(200);
    }

    private Tokens loginFlowAgain(MobileNumber m, String client) throws Exception {
        clock.advance(Duration.ofSeconds(61));
        return loginFlow(m, client);
    }

    @Test
    void anInvitedPersonMayLogOutBeforeTheWelcomeStep() throws Exception {
        MobileNumber m = TestLogin.randomMobile();
        login.member(society, m, "New Admin", Set.of(Role.SOCIETY_ADMIN), MemberStatus.INVITED);
        Tokens t = loginFlow(m, "WEB");
        mvc.perform(post("/api/v1/auth/logout").header("Authorization", "Bearer " + t.access())).andExpect(status().isNoContent());
    }

    @Test
    void renewalWritesNoTokenToTheLog(CapturedOutput output) throws Exception {
        Tokens t = newPerson("MOBILE");
        MvcResult r = api.refreshWithBody(t.refresh()).andReturn();
        String next = JsonPath.read(r.getResponse().getContentAsString(), "$.refreshToken");
        String access = JsonPath.read(r.getResponse().getContentAsString(), "$.accessToken");
        clock.advance(Duration.ofMinutes(5));
        api.refreshWithBody(t.refresh()).andExpect(status().isUnauthorized());
        assertThat(output.getAll()).doesNotContain(t.refresh()).doesNotContain(next).doesNotContain(access).doesNotContain(t.access());
    }

    @Test
    void tokensAreStoredOnlyAsHashes() throws Exception {
        Tokens t = newPerson("MOBILE");
        assertThat(jdbc.queryForObject("select count(*) from refresh_token where token_hash = ?", Integer.class, t.refresh())).isZero();
        assertThat(jdbc.queryForObject("select count(*) from refresh_token where token_hash = ?", Integer.class,
                hasher.hash(t.refresh()))).isEqualTo(1);
    }
}
