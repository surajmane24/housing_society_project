package com.hsp.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.auth.service.HmacHasher;
import com.hsp.auth.config.JwtConfig;
import com.hsp.common.limit.CallerPlaces;
import com.hsp.common.limit.CallerPlaces.Caller;
import com.hsp.common.limit.CallerPlaces.Kind;
import com.hsp.common.limit.PersonPlaces.Place;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestProxy;
import com.hsp.common.testsupport.TestProxy.Answer;
import com.hsp.common.testsupport.probe.StreamProbeController;
import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.zaxxer.hikari.HikariDataSource;
import java.io.IOException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;

/**
 * B-120 (AC-B120.3, .4, .6, .8) on the real server, with the figures of {@code application.yml}: whose places a request takes, when it is refused, and that every
 * place comes back. The only setting that differs is the longest wait: minutes, so that the speed of the computer decides nothing. The proxy of this server is this
 * computer (ADR-019), so a test can be several callers.
 */
@TestPropertySource(properties = {"hsp.limits.requests-at-a-time.wait=5m", "spring.datasource.hikari.connection-timeout=300000", "server.forward-headers-strategy=native",
        "server.tomcat.remoteip.remote-ip-header=X-Forwarded-For", "server.tomcat.remoteip.internal-proxies=127.0.0.1"})
@DirtiesContext
@ExtendWith(OutputCaptureExtension.class)
class CallerPlacesIT extends AbstractIntegrationTest {

    private static final String ME = "/api/v1/me";
    private static final String REFUSED = "too many requests at the same time";
    private static final int RUNNING = 4;
    private static final int ALL = 50;

    @Autowired CallerPlaces places;
    @Autowired TestLogin login;
    @Autowired HmacHasher hasher;
    @Autowired MutableClock clock;
    @Autowired HikariDataSource pool;
    @LocalServerPort int port;

    private final List<Socket> open = new ArrayList<>();
    private final List<Place> taken = java.util.Collections.synchronizedList(new ArrayList<>());
    private ExecutorService threads;
    private LoggedIn person;
    private String address;

    @BeforeEach
    void nobodyIsHere() {
        threads = Executors.newCachedThreadPool();
        person = login.active(Set.of(Role.OWNER));
        address = TestLogin.randomAddress();
        StreamProbeController.go = new CountDownLatch(1);
        until(() -> places.callers() == 0, "a caller has a place from before");
    }

    @AfterEach
    void everythingEnds() throws IOException {
        StreamProbeController.go.countDown();
        threads.shutdownNow();
        taken.forEach(Place::close);
        for (Socket s : open) {
            s.close();
        }
        clock.reset();
    }

    private static void until(BooleanSupplier isSo, String otherwise) {
        for (int i = 0; !isSo.getAsBoolean(); i++) {
            assertThat(i).as(otherwise).isLessThan(6000);
            try {
                Thread.sleep(10);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    private static Caller of(LoggedIn who) {
        return Caller.person(who.person().getId(), who.sessionId());
    }

    private Caller from(String networkAddress) {
        return Caller.address(hasher.networkHash(networkAddress));
    }

    /** Takes every place of a caller, at work and waiting, without a request. */
    private void fill(Caller caller) {
        for (int i = 0; i < RUNNING; i++) {
            taken.add(places.take(Kind.ORDINARY, caller));
        }
        for (int i = RUNNING; i < ALL; i++) {
            threads.submit(() -> places.take(Kind.ORDINARY, caller));
        }
        until(() -> places.inUse(Kind.ORDINARY, caller) == ALL, "not all places are taken");
    }

    private Socket begin(String head, String from) throws IOException {
        Socket s = new Socket("127.0.0.1", port);
        open.add(s);
        TestProxy.send(s, "localhost", head + (from == null ? "" : "\nX-Forwarded-For: " + from), new byte[0]);
        s.setSoTimeout(120_000);
        return s;
    }

    private Socket begin(LoggedIn who, String path) throws IOException {
        return begin("GET " + path + "\nAuthorization: " + who.bearer(), address);
    }

    private Answer send(String token, String from) throws IOException {
        return TestProxy.read(begin("GET " + ME + (token == null ? "" : "\nAuthorization: " + token), from));
    }

    private static void refused(Answer a) {
        assertThat(a.status()).isEqualTo(429);
        assertThat((String) JsonPath.read(a.body(), "$.code")).isEqualTo("RATE_LIMITED");
        assertThat((String) JsonPath.read(a.body(), "$.limit")).isEqualTo("requests-at-a-time");
        assertThat((Integer) JsonPath.read(a.body(), "$.retryAfterSeconds")).isEqualTo(2);
        assertThat((String) JsonPath.read(a.body(), "$.detail")).isEqualTo("Too many requests at the same time. Please wait a moment and try again.");
        assertThat(a.header("Retry-After")).containsExactly("2");
        assertThat(a.header("X-Request-Id")).hasSize(1);
    }

    private int waitingForAConnection() {
        return pool.getHikariPoolMXBean().getThreadsAwaitingConnection();
    }

    /** AC-B120.3: with every connection of the server in use, 4 requests of a person ask for one, 46 wait without, and the 51st is answered. */
    @Test
    void theFifthToTheFiftiethWaitWithoutAConnectionAndTheNextIsRefusedAtOnce() throws Exception {
        List<Connection> all = new ArrayList<>();
        try {
            for (int i = 0; i < pool.getMaximumPoolSize(); i++) {
                all.add(pool.getConnection());
            }
            List<Socket> fifty = new ArrayList<>();
            for (int i = 0; i < ALL; i++) {
                fifty.add(begin(person, ME));
            }
            until(() -> places.inUse(Kind.ORDINARY, of(person)) == ALL, "50 requests are on their way");
            until(() -> waitingForAConnection() == RUNNING, "4 of them ask for a connection");
            refused(TestProxy.read(begin(person, ME)));
            assertThat(waitingForAConnection()).isEqualTo(RUNNING);
            // the check of the container: from inside, so with an address of its own, and it needs no connection
            assertThat(TestProxy.read(begin("GET /actuator/health/readiness", null)).status()).isEqualTo(200);
            for (Connection c : all) {
                c.close();
            }
            all.clear();
            for (Socket s : fifty) {
                assertThat(TestProxy.read(s).status()).isEqualTo(200);
            }
        } finally {
            for (Connection c : all) {
                c.close();
            }
        }
        until(() -> places.callers() == 0, "all places come back");
        assertThat(TestProxy.read(begin(person, ME)).status()).isEqualTo(200);
    }

    /** AC-B120.4. */
    @Test
    void twoPersonsBehindOneAddressHaveTheirOwnAndTwoSessionsOfOnePersonShare() throws Exception {
        LoggedIn neighbour = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn phone = login.login(person.member(), "MOBILE");
        fill(of(person));
        refused(send(person.bearer(), address));
        refused(send(phone.bearer(), TestLogin.randomAddress()));
        assertThat(send(neighbour.bearer(), address).status()).isEqualTo(200);
        assertThat(send(null, address).status()).as("nobody's token: the address has places of its own").isEqualTo(401);
        fill(from(address));
        assertThat(send(neighbour.bearer(), address).status()).as("a login never counts for the address").isEqualTo(200);
    }

    private String signed(String key, UUID who, UUID session, Instant end) {
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer(JwtConfig.ISSUER).subject(who.toString()).claim("sid", session.toString()).issuedAt(end.minusSeconds(60)).expiresAt(end).build();
        return "Bearer " + new NimbusJwtEncoder(new ImmutableSecret<>(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256")))
                .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    /** Whoever has no valid token of a person never takes a place of his, and his own count is the one of the network address. */
    @Test
    void aTokenThatIsNotValidCountsForTheAddressAndNeverForThePerson() throws Exception {
        UUID who = person.person().getId();
        String right = person.bearer();
        LoggedIn loggedOut = login.login(person.member(), "WEB");
        assertThat(send(loggedOut.bearer(), address).status()).isEqualTo(200);
        OwnerJdbc.template().update("update login_session set ended_at = now(), end_reason = 'LOGOUT' where id = ?", loggedOut.sessionId());
        assertThat(send(loggedOut.bearer(), address).status()).as("the login check finds out, and the filter remembers it").isEqualTo(401);

        Map<String, String> bad = new LinkedHashMap<>();
        bad.put("no token", null);
        bad.put("expired", signed("local-only-test-jwt-secret-0123456789abcdef", who, person.sessionId(), clock.instant().minusSeconds(1)));
        bad.put("another key", signed("another-key-another-key-another-key-0123", who, person.sessionId(), clock.instant().plusSeconds(300)));
        bad.put("changed", right.substring(0, right.length() - 3) + (right.endsWith("AAA") ? "BBB" : "AAA"));
        bad.put("not a token", "Bearer x.y.z");
        bad.put("two parts", "Bearer " + right.substring(7, right.lastIndexOf('.')));
        bad.put("logged out", loggedOut.bearer());
        fill(of(person));
        for (Map.Entry<String, String> token : bad.entrySet()) {
            assertThat(send(token.getValue(), address).status()).as(token.getKey() + ": all places of the person are taken, and it does not matter").isEqualTo(401);
        }
        refused(send(right, address)); // the control
        String crowd = TestLogin.randomAddress();
        fill(from(crowd));
        for (Map.Entry<String, String> token : bad.entrySet()) {
            Answer a = send(token.getValue(), crowd);
            assertThat(a.status()).as(token.getKey() + ": counts for the address").isEqualTo(429);
        }
        assertThat(places.inUse(Kind.ORDINARY, of(person))).isEqualTo(ALL);
    }

    /** ADR-006, ADR-019: the address is the one that the proxy saw; what the caller claims stands before it and changes nothing. One IPv6 home is one address. */
    @Test
    void onlyTheProxySaysWhoTheCallerIs() throws Exception {
        fill(from(address));
        refused(send(null, address));
        refused(send(null, "203.0.113.7, " + address));
        assertThat(send(null, address + ", 203.0.113.7").status()).as("the claim of another caller takes no place of this one").isEqualTo(401);
        fill(from("2001:db8:1:2::1"));
        refused(send(null, "2001:db8:1:2:ffff::9"));
        assertThat(send(null, "2001:db8:1:3::1").status()).isEqualTo(401);
        // a public address with the damaged token of an old login (trap 5 of F-002) counts for the address too
        refused(TestProxy.read(begin("POST /api/v1/auth/refresh\nAuthorization: " + person.bearer() + "\nContent-Length: 0", address)));
        assertThat(TestProxy.read(begin("GET /actuator/health/readiness", null)).status()).as("the check of the container has an address of its own").isEqualTo(200);
    }

    /** AC-B120.6. */
    @Test
    void everyEndGivesThePlaceBack() throws Exception {
        for (Map.Entry<String, Integer> end : Map.of(ME, 200, "/api/v1/people", 403, "/api/v1/nothing-here", 404, "/api/v1/_probe/async/other/fails", 500, "/api/v1/_probe/async/other/broken", 500, "/api/v1/_probe/async/other/timeout", 500).entrySet()) {
            // a time-out answers 503, or 500 when the interrupted work was quicker: both are ends
            assertThat(TestProxy.read(begin(person, end.getKey())).status()).as(end.getKey()).isIn(end.getValue(), end.getKey().endsWith("timeout") ? 503 : end.getValue());
            until(() -> places.callers() == 0, end.getKey());
        }
        List<Socket> later = new ArrayList<>();
        for (int i = 0; i < RUNNING; i++) {
            later.add(begin(person, "/api/v1/_probe/async/other/" + (i % 2 == 0 ? "later" : "stream")));
        }
        until(() -> places.inUse(Kind.ORDINARY, of(person)) == RUNNING, "four answers that are written later");
        Socket waits = begin(person, ME);
        Socket gone = begin(person, ME);
        until(() -> places.inUse(Kind.ORDINARY, of(person)) == RUNNING + 2, "two wait");
        gone.close(); // while it waits
        later.getFirst().close(); // in the middle of its answer
        StreamProbeController.go.countDown();
        assertThat(TestProxy.read(waits).status()).isEqualTo(200);
        until(() -> places.callers() == 0, "a broken connection, an answer that was streamed");
        Socket endless = begin(person, "/api/v1/_probe/async/other/endless");
        assertThat(endless.getInputStream().readNBytes(100_000)).hasSize(100_000);
        endless.close();
        until(() -> places.callers() == 0, "the caller went away in the middle of the answer");
        assertThat(places.inUse(Kind.ORDINARY, of(person))).isZero();
    }

    /** AC-B120.8. */
    @Test
    void theLogNamesACallerOnceInTenMinutesWithIdsOnly(CapturedOutput log) throws Exception {
        fill(of(person));
        fill(from(address));
        for (int i = 0; i < 3; i++) {
            refused(send(person.bearer(), address));
            refused(send(null, address));
        }
        List<String> lines = log.getAll().lines().filter(l -> l.contains(REFUSED)).toList();
        assertThat(lines).hasSize(2).allMatch(l -> l.contains(" WARN ") && l.contains("limit=requests-at-a-time"));
        assertThat(lines.get(0)).contains("person=" + person.person().getId(), "session=" + person.sessionId());
        assertThat(lines.get(1)).contains("address=" + hasher.networkHash(address));
        assertThat(String.join("", lines)).doesNotContain(address, person.person().getName(), person.person().getMobile().e164().substring(3), person.bearer().substring(7));
        clock.advance(Duration.ofMinutes(9));
        refused(send(null, address));
        assertThat(log.getAll().lines().filter(l -> l.contains(REFUSED))).hasSize(2);
        clock.advance(Duration.ofMinutes(1));
        refused(send(null, address));
        assertThat(log.getAll().lines().filter(l -> l.contains(REFUSED))).hasSize(3);
    }
}
