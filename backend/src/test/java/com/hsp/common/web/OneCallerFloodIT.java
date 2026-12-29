package com.hsp.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.limit.CallerPlaces;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestProxy;
import com.hsp.common.testsupport.TestProxy.Answer;
import com.zaxxer.hikari.HikariDataSource;
import java.io.IOException;
import java.net.ConnectException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;

/**
 * B-120 (AC-B120.1, .2): one caller sends requests without a pause from many connections at the same moment. Meanwhile a person of another society reads and saves: every
 * one of his requests is answered, and the pool never runs out of connections, so nobody waits for one. The test counts; it looks at no clock. The flood goes on until
 * the other person has finished, so they really run together on a computer of any speed.
 */
@TestPropertySource(properties = {"server.forward-headers-strategy=native", "server.tomcat.remoteip.remote-ip-header=X-Forwarded-For",
        "server.tomcat.remoteip.internal-proxies=127.0.0.1"})
@DirtiesContext
class OneCallerFloodIT extends AbstractIntegrationTest {

    private static final int CONNECTIONS = 80;
    private static final int ROUNDS = 20;

    /** Who sends the flood. */
    enum Flood { SOCIETY_ADMIN, TREASURER, RESIDENT, ONE_NUMBER_WITHOUT_LOGIN, MANY_NUMBERS_WITHOUT_LOGIN }

    @Autowired CallerPlaces places;
    @Autowired TestLogin login;
    @Autowired HikariDataSource pool;
    @LocalServerPort int port;

    private final List<Socket> slow = new ArrayList<>();
    private ExecutorService threads;

    @BeforeEach
    void start() {
        threads = Executors.newCachedThreadPool();
    }

    @AfterEach
    void stop() throws IOException {
        threads.shutdownNow();
        for (Socket s : slow) {
            s.close();
        }
    }

    private Socket open() throws Exception {
        for (int i = 0; ; i++) {
            try {
                return new Socket("127.0.0.1", port);
            } catch (ConnectException e) { // the queue of the port is short
                assertThat(i).isLessThan(200);
                Thread.sleep(20);
            }
        }
    }

    private Answer send(String line, String bearer, String from, String body) throws Exception {
        try (Socket s = open()) {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            TestProxy.send(s, "localhost", line + "\nX-Forwarded-For: " + from + (bearer == null ? "" : "\nAuthorization: " + bearer)
                    + (body.isEmpty() ? "" : "\nContent-Type: application/json\nIdempotency-Key: " + UUID.randomUUID() + "\nContent-Length: " + bytes.length), bytes);
            s.setSoTimeout(120_000);
            return TestProxy.read(s);
        }
    }

    /** One request of the flood: readings, files, and changes that wait for each other or are refused. */
    private Answer next(Flood flood, LoggedIn caller, String from, int i) throws Exception {
        String wrongNumber = "{\"mobile\":\"" + (flood == Flood.ONE_NUMBER_WITHOUT_LOGIN ? "+919811100000" : TestLogin.randomMobile().e164()) + "\"}";
        if (caller == null) {
            return i % 4 == 0 ? send("GET /api/v1/me", null, from, "") : send("POST /api/v1/auth/otp", null, from, wrongNumber);
        }
        return switch (i % 5) {
            case 0 -> send("GET /api/v1/me", caller.bearer(), from, "");
            case 1 -> send("GET /api/v1/notices/" + UUID.randomUUID() + "/files/" + UUID.randomUUID(), caller.bearer(), from, "");
            case 2 -> send("GET /api/v1/notices", caller.bearer(), from, "");
            default -> flood == Flood.TREASURER
                    ? send("POST /api/v1/expenses", caller.bearer(), from, "{\"expenseDate\":\"2026-01-01\",\"category\":\"OTHER\",\"vendor\":\"A\",\"amount\":\"1.00\",\"description\":\"Test\",\"paymentMode\":\"CASH\",\"fileIds\":[]}")
                    : send("POST /api/v1/wings", caller.bearer(), from, "{\"code\":\"F" + i % 3 + "\"}"); // a resident is refused, an admin is told that it exists
        };
    }

    @ParameterizedTest
    @EnumSource(Flood.class)
    void nobodyElseWaitsForAConnection(Flood flood) throws Exception {
        LoggedIn caller = switch (flood) {
            case SOCIETY_ADMIN -> login.active(Set.of(Role.SOCIETY_ADMIN));
            case TREASURER -> login.active(Set.of(Role.TREASURER));
            case RESIDENT -> login.active(Set.of(Role.OWNER));
            default -> null;
        };
        LoggedIn other = login.active(Set.of(Role.SOCIETY_ADMIN));
        String from = TestLogin.randomAddress();
        String elsewhere = TestLogin.randomAddress();
        AtomicBoolean on = new AtomicBoolean(true);
        AtomicInteger most = new AtomicInteger();
        Map<Integer, AtomicInteger> answers = new ConcurrentHashMap<>();

        if (caller != null) { // bodies that do not come: they keep the places for uploads
            for (int i = 0; i < 6; i++) {
                Socket s = open();
                slow.add(s);
                TestProxy.send(s, "localhost", "POST /api/v1/notice-files\nX-Forwarded-For: " + from + "\nAuthorization: " + caller.bearer()
                        + "\nContent-Type: multipart/form-data; boundary=x\nContent-Length: 1000000", new byte[] {'-'});
            }
        }
        Future<?> counting = threads.submit(() -> {
            while (on.get()) {
                most.accumulateAndGet(pool.getHikariPoolMXBean().getActiveConnections(), Math::max);
                Thread.onSpinWait();
            }
        });
        List<Future<?>> all = new ArrayList<>();
        for (int c = 0; c < CONNECTIONS; c++) {
            int first = c;
            all.add(threads.submit(() -> {
                int i = first;
                do {
                    answers.computeIfAbsent(next(flood, caller, from, i++).status(), s -> new AtomicInteger()).incrementAndGet();
                } while (on.get());
                return null;
            }));
        }
        for (int round = 0; round < ROUNDS; round++) {
            assertThat(send("GET /api/v1/me", other.bearer(), elsewhere, "").status()).isEqualTo(200);
            assertThat(send("POST /api/v1/wings", other.bearer(), elsewhere, "{\"code\":\"W" + round + "\"}").status()).isEqualTo(201);
        }
        on.set(false);
        for (Future<?> f : all) {
            f.get(3, TimeUnit.MINUTES);
        }
        counting.get(1, TimeUnit.MINUTES);

        assertThat(most.get()).as("connections in use; with all %d in use somebody would wait", pool.getMaximumPoolSize()).isPositive().isLessThan(pool.getMaximumPoolSize());
        assertThat(answers.keySet()).as("%s", answers).allMatch(s -> s < 500);
        assertThat(OwnerJdbc.template().queryForObject("select count(*) from wing where society_id = ?", Integer.class, other.society().getId())).isEqualTo(ROUNDS);
        for (Socket s : slow) {
            s.close();
        }
        for (int i = 0; places.callers() != 0; i++) {
            assertThat(i).as("a place did not come back").isLessThan(3000);
            Thread.sleep(10);
        }
    }
}
