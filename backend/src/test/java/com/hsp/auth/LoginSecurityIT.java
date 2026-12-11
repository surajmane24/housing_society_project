package com.hsp.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.AuthApi;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.RecordingLoginCodeSender;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.MemberStatus;
import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import java.time.Duration;
import java.util.Date;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Security Tester, F-002 slice A: attacks on the login. Tests named {@code knownGap_} record an open finding of
 * {@code 05-security-report.md}; when the finding is fixed they fail and must be turned round.
 */
class LoginSecurityIT extends AbstractIntegrationTest {

    /** The marked value of the {@code test} profile (application-test.yml), 43 bytes. */
    private static final String TEST_KEY = "local-only-test-jwt-secret-0123456789abcdef";

    @Autowired AuthApi api;
    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired RecordingLoginCodeSender sender;
    @Autowired MutableClock clock;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate tx;

    @AfterEach
    void reset() {
        clock.reset();
    }

    private MobileNumber activePerson() {
        MobileNumber m = TestLogin.randomMobile();
        login.member(login.society(), m, "Asha Test", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        return m;
    }

    private int me(String token) throws Exception {
        return mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token)).andReturn().getResponse().getStatus();
    }

    private String wrongCodeFor(MobileNumber m) {
        return sender.lastCode(m).orElseThrow().equals("000000") ? "111111" : "000000";
    }

    /** Headers that a caller can invent do not move the request to another address (BR-6). */
    @Test
    void inventedForwardingHeadersDoNotEscapeTheAddressLimit() throws Exception {
        String address = TestLogin.randomAddress();
        for (int i = 0; i < 30; i++) {
            api.requestCode(TestLogin.randomMobile(), address).andExpect(status().isAccepted());
        }
        for (String header : new String[] {"X-Forwarded-For", "X-Real-IP", "Forwarded"}) {
            mvc.perform(post("/api/v1/auth/otp").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"mobile\":\"" + TestLogin.randomMobile().e164() + "\"}")
                            .header(header, header.equals("Forwarded") ? "for=203.0.113.9" : "203.0.113.9")
                            .with(r -> {
                                r.setRemoteAddr(address);
                                return r;
                            }))
                    .andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("RATE_LIMITED"));
        }
    }

    /** "alg none" and another algorithm with the right key are refused, also for a live session. */
    @Test
    void unsignedTokensAndOtherAlgorithmsAreRefused() throws Exception {
        LoggedIn in = login.active(Set.of(Role.OWNER));
        JWTClaimsSet claims = claims(in).expirationTime(Date.from(clock.instant().plusSeconds(300))).build();
        assertThat(me(new PlainJWT(claims).serialize())).isEqualTo(401);
        // a key of 64 bytes is needed for HS512, so it is the test key padded with zero bytes: the same HMAC key
        byte[] padded = java.util.Arrays.copyOf(TEST_KEY.getBytes(java.nio.charset.StandardCharsets.UTF_8), 64);
        SignedJWT hs512 = new SignedJWT(new JWSHeader(JWSAlgorithm.HS512), claims);
        hs512.sign(new MACSigner(padded));
        assertThat(me(hs512.serialize())).isEqualTo(401);
        // control: the same claims with HS256 are accepted, so the refusals above are about the algorithm
        assertThat(me(hs256(claims))).isEqualTo(200);
    }

    /**
     * SEC-12 (fixed in FR-1, turned round from knownGap_): a stranger asks for codes again and again and sends wrong codes,
     * with and without the id of his own request. The code of the real owner still works afterwards.
     */
    @Test
    void aStrangerCannotUseUpTheTriesOrTheCodeOfAVictim() throws Exception {
        MobileNumber victim = activePerson();
        api.requestCode(victim, TestLogin.randomAddress()).andExpect(status().isAccepted());
        String victimId = api.lastRequestId(victim);
        String victimCode = sender.lastCode(victim).orElseThrow();
        for (int round = 0; round < 4; round++) { // 5 codes an hour: the person asked once, the stranger 4 times
            clock.advance(Duration.ofSeconds(61));
            api.requestCode(victim, TestLogin.randomAddress()).andExpect(status().isAccepted());
            String strangerId = api.lastRequestId(victim);
            String wrong = victimCode.equals("000000") || sender.lastCode(victim).orElseThrow().equals("000000") ? "111111" : "000000";
            for (int i = 0; i < 5; i++) {
                api.loginWithId(strangerId, victim, wrong, "WEB", TestLogin.randomAddress())
                        .andExpect(jsonPath("$.code").value("OTP_INCORRECT"));
            }
            api.loginWithId(strangerId, victim, wrong, "WEB", TestLogin.randomAddress())
                    .andExpect(jsonPath("$.code").value("OTP_NOT_VALID"));
            // without the right id nothing can be guessed and nothing is used up
            api.loginWithId(UUID.randomUUID().toString(), victim, victimCode, "WEB", TestLogin.randomAddress())
                    .andExpect(jsonPath("$.code").value("OTP_NOT_VALID"));
        }
        assertThat(jdbc.queryForObject("select attempts from login_code where id = ?::uuid", Integer.class, victimId)).isZero();
        api.loginWithId(victimId, victim, victimCode, "WEB", TestLogin.randomAddress()).andExpect(status().isOk());
    }

    /**
     * SEC-13 (fixed in FR-2, turned round from knownGap_): one address could guess five times on every one of its 30 codes an
     * hour. Now 20 wrong codes are counted and the rest is refused, also the first try on every further number.
     */
    @Test
    void wrongCodesAreLimitedPerAddress() throws Exception {
        String attacker = TestLogin.randomAddress();
        int counted = 0;
        int refused = 0;
        for (int n = 0; n < 30; n++) {
            MobileNumber m = activePerson();
            api.requestCode(m, attacker).andExpect(status().isAccepted());
            for (int i = 0; i < 5; i++) {
                int s = api.login(m, wrongCodeFor(m), "WEB", attacker).andReturn().getResponse().getStatus();
                if (s == 400) {
                    counted++;
                } else if (s == 429) {
                    refused++;
                }
            }
            if (counted >= 20) {
                break;
            }
        }
        assertThat(counted).isEqualTo(20);
        MobileNumber next = activePerson();
        api.requestCode(next, TestLogin.randomAddress()).andExpect(status().isAccepted());
        api.login(next, wrongCodeFor(next), "WEB", attacker).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("TOO_MANY_WRONG_CODES"));
        assertThat(refused).isZero();
    }

    /** SEC-16: a copied token that is used inside the reuse window gets its own chain, and nothing is recorded. */
    @Test
    void knownGap_aCopiedTokenUsedInsideTheWindowLivesOnWithoutARecord() throws Exception {
        MobileNumber m = activePerson();
        api.requestCode(m, TestLogin.randomAddress()).andExpect(status().isAccepted());
        String first = refreshToken(api.login(m, sender.lastCode(m).orElseThrow(), "MOBILE").andReturn());
        String owner = refreshToken(api.refreshWithBody(first).andExpect(status().isOk()).andReturn());
        clock.advance(Duration.ofSeconds(20));
        String thief = refreshToken(api.refreshWithBody(first).andExpect(status().isOk()).andReturn());
        for (int day = 0; day < 3; day++) {
            clock.advance(Duration.ofDays(20));
            owner = refreshToken(api.refreshWithBody(owner).andExpect(status().isOk()).andReturn());
            thief = refreshToken(api.refreshWithBody(thief).andExpect(status().isOk()).andReturn());
        }
        Integer recorded = jdbc.queryForObject("select count(*) from audit_log where action = 'SESSION_REUSED' and actor = "
                + "(select id::text from person where mobile = ?)", Integer.class, m.e164());
        assertThat(recorded).isZero();
    }

    /** SEC-17: the append-only trigger does not cover TRUNCATE. Rolled back, so other tests keep their rows. */
    @Test
    void knownGap_theAuditLogCanBeTruncated() {
        login.active(Set.of(Role.OWNER));
        tx.executeWithoutResult(status -> {
            jdbc.execute("truncate audit_log");
            assertThat(jdbc.queryForObject("select count(*) from audit_log", Integer.class)).isZero();
            status.setRollbackOnly();
        });
    }

    /** SEC-20: a correctly signed token without {@code exp} is accepted as long as the session lives. */
    @Test
    void knownGap_aSignedTokenWithoutExpiryIsAccepted() throws Exception {
        LoggedIn in = login.active(Set.of(Role.OWNER));
        assertThat(me(hs256(claims(in).build()))).isEqualTo(200);
    }

    private JWTClaimsSet.Builder claims(LoggedIn in) {
        return new JWTClaimsSet.Builder().issuer("hsp").subject(in.person().getId().toString())
                .claim("sid", in.sessionId().toString()).issueTime(Date.from(clock.instant()));
    }

    private static String hs256(JWTClaimsSet claims) throws Exception {
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner(TEST_KEY));
        return jwt.serialize();
    }

    private static String refreshToken(org.springframework.test.web.servlet.MvcResult r) throws Exception {
        return JsonPath.read(r.getResponse().getContentAsString(), "$.refreshToken");
    }
}
