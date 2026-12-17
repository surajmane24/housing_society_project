package com.hsp.common.security;

import com.hsp.common.testsupport.OwnerJdbc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.people.entity.MemberStatus;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.MockMvc;

/**
 * AC-2.7, AC-3.5, AC-3.8, AC-6.8, BR-9: the request path after login (design 5.2): token check, session check, access
 * check from the database, society context, auditor.
 */
class SessionAuthenticationIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    JdbcTemplate jdbc = OwnerJdbc.template();
    @Autowired MutableClock clock;

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    private static final String WHOAMI = "/api/v1/_probe/whoami";

    private String token(String key, String alg, Instant issued, Duration ttl, String issuer, UUID person, UUID session) {
        var keySpec = new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        var claims = JwtClaimsSet.builder().issuer(issuer).subject(person.toString()).claim("sid", session.toString())
                .issuedAt(issued).expiresAt(issued.plus(ttl)).build();
        return new NimbusJwtEncoder(new ImmutableSecret<>(keySpec))
                .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    private static final String TEST_KEY = "local-only-test-jwt-secret-0123456789abcdef";

    @Test
    void withoutATokenEverythingIs401InTheStandardFormat() throws Exception {
        mvc.perform(get(WHOAMI)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(header().string("WWW-Authenticate", "Bearer"));
    }

    @Test
    void aValidTokenGivesTheUserAndTheSocietyOfTheSessionAndTheContextIsRestored() throws Exception {
        LoggedIn in = login.active(EnumSet.of(Role.TREASURER));
        SocietyContext.set(null);
        mvc.perform(get(WHOAMI).header("Authorization", in.bearer())).andExpect(status().isOk())
                .andExpect(jsonPath("$.personId").value(in.person().getId().toString()))
                .andExpect(jsonPath("$.societyId").value(in.society().getId().toString()))
                .andExpect(jsonPath("$.contextSociety").value(in.society().getId().toString()))
                .andExpect(jsonPath("$.permissions[?(@=='PEOPLE_VIEW_MOBILE')]").exists())
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")));
        assertThat(SocietyContext.current()).isNull();
    }

    @Test
    void forgedExpiredAndMalformedTokensAreRefused() throws Exception {
        LoggedIn in = login.active(EnumSet.of(Role.OWNER));
        UUID p = in.person().getId();
        var now = clock.instant();
        String good = token(TEST_KEY, "HS256", now, Duration.ofMinutes(10), "hsp", p, in.sessionId());
        mvc.perform(get(WHOAMI).header("Authorization", "Bearer " + good)).andExpect(status().isOk());

        String otherKey = token("another-key-another-key-another-key-0123", "HS256", now, Duration.ofMinutes(10), "hsp", p, in.sessionId());
        String wrongIssuer = token(TEST_KEY, "HS256", now, Duration.ofMinutes(10), "evil", p, in.sessionId());
        String expired = token(TEST_KEY, "HS256", now.minusSeconds(700), Duration.ofMinutes(10), "hsp", p, in.sessionId());
        String noneAlg = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"alg\":\"none\"}".getBytes(StandardCharsets.UTF_8))
                + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(
                        ("{\"iss\":\"hsp\",\"sub\":\"" + p + "\",\"sid\":\"" + in.sessionId() + "\",\"exp\":" + (now.getEpochSecond() + 600) + "}")
                                .getBytes(StandardCharsets.UTF_8)) + ".";
        String unknownSession = token(TEST_KEY, "HS256", now, Duration.ofMinutes(10), "hsp", p, UUID.randomUUID());
        String otherPerson = token(TEST_KEY, "HS256", now, Duration.ofMinutes(10), "hsp", UUID.randomUUID(), in.sessionId());
        for (String bad : new String[] {otherKey, wrongIssuer, expired, noneAlg, unknownSession, otherPerson, "garbage", good + "x", ""}) {
            mvc.perform(get(WHOAMI).header("Authorization", "Bearer " + bad)).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        }
        mvc.perform(get(WHOAMI).header("Authorization", "Basic dXNlcjpwYXNz")).andExpect(status().isUnauthorized());
    }

    @Test
    void theAccessTokenExpiresAfterTenMinutesOnTheApplicationClock() throws Exception {
        LoggedIn in = login.active(EnumSet.of(Role.OWNER));
        clock.advance(Duration.ofMinutes(9).plusSeconds(55));
        mvc.perform(get(WHOAMI).header("Authorization", in.bearer())).andExpect(status().isOk());
        clock.advance(Duration.ofSeconds(10));
        mvc.perform(get(WHOAMI).header("Authorization", in.bearer())).andExpect(status().isUnauthorized());
    }

    @Test
    void anEndedSessionIsRefusedAtOnce() throws Exception {
        LoggedIn in = login.active(EnumSet.of(Role.OWNER));
        mvc.perform(get(WHOAMI).header("Authorization", in.bearer())).andExpect(status().isOk());
        jdbc.update("update login_session set ended_at = ?, end_reason = 'LOGOUT' where id = ?", java.sql.Timestamp.from(Instant.now()), in.sessionId());
        mvc.perform(get(WHOAMI).header("Authorization", in.bearer())).andExpect(status().isUnauthorized());
    }

    @Test
    void aSessionPastItsLastDayIsRefused() throws Exception {
        LoggedIn in = login.active(EnumSet.of(Role.OWNER));
        jdbc.update("update login_session set expires_at = ? where id = ?", java.sql.Timestamp.from(clock.instant().minusSeconds(1)), in.sessionId());
        mvc.perform(get(WHOAMI).header("Authorization", in.bearer())).andExpect(status().isUnauthorized());
    }

    @Test
    void deactivatedAndDeletedPeopleAreRefusedWithTheNextRequest() throws Exception {
        for (String change : new String[] {
            "update society_member set status = 'DEACTIVATED' where id = ?",
            "update society_member set deleted_at = now(), deleted_by = 'test' where id = ?",
            "update person set deleted_at = now(), deleted_by = 'test' where id = (select person_id from society_member where id = ?)",
            "update society set deleted_at = now(), deleted_by = 'test' where id = (select society_id from society_member where id = ?)"}) {
            LoggedIn in = login.active(EnumSet.of(Role.OWNER));
            mvc.perform(get(WHOAMI).header("Authorization", in.bearer())).andExpect(status().isOk());
            jdbc.update(change, in.member().getId());
            mvc.perform(get(WHOAMI).header("Authorization", in.bearer())).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void aRoleChangeAppliesWithTheNextRequestWithoutANewLogin() throws Exception {
        LoggedIn in = login.active(EnumSet.of(Role.OWNER));
        String peopleView = "/api/v1/_probe/people-view";
        mvc.perform(get(peopleView).header("Authorization", in.bearer())).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        jdbc.update("update society_member set roles = array['OWNER','COMMITTEE_MEMBER']::varchar[] where id = ?", in.member().getId());
        mvc.perform(get(peopleView).header("Authorization", in.bearer())).andExpect(status().isOk());
        jdbc.update("update society_member set roles = array['OWNER']::varchar[] where id = ?", in.member().getId());
        mvc.perform(get(peopleView).header("Authorization", in.bearer())).andExpect(status().isForbidden());
    }

    @Test
    void anInvitedPersonHasOnlyProfileAndLogoutUntilTheWelcomeStep() throws Exception {
        var society = login.society();
        LoggedIn in = login.login(login.member(society, Set.of(Role.SOCIETY_ADMIN), MemberStatus.INVITED), "WEB");
        mvc.perform(get(WHOAMI).header("Authorization", in.bearer())).andExpect(status().isOk())
                .andExpect(jsonPath("$.permissions.length()").value(2));
        mvc.perform(get("/api/v1/_probe/people-view").header("Authorization", in.bearer())).andExpect(status().isForbidden());
        // the invite runs out: the person can no longer use the session
        clock.advance(Duration.ofDays(31));
        mvc.perform(get(WHOAMI).header("Authorization", in.bearer())).andExpect(status().isUnauthorized());
    }

    @Test
    void recordsCreatedByALoggedInPersonCarryThePersonNotSystem() throws Exception {
        LoggedIn in = login.active(EnumSet.of(Role.OWNER));
        mvc.perform(post("/api/v1/_probe/record").header("Authorization", in.bearer())).andExpect(status().isCreated())
                .andExpect(jsonPath("$.createdBy").value(in.person().getId().toString()));
    }

    @Test
    void corsAllowsCookiesOnlyOnTheAuthPaths() throws Exception {
        mvc.perform(options("/api/v1/auth/refresh").header("Origin", "http://localhost:3000")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
        mvc.perform(options("/api/v1/people").header("Origin", "http://localhost:3000")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"))
                .andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));
        mvc.perform(options("/api/v1/auth/refresh").header("Origin", "http://evil.example")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
    }
}
