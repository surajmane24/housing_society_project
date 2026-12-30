package com.hsp.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.auth.service.HmacHasher;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.limit.CallerPlaces;
import com.hsp.common.limit.CallerPlaces.Caller;
import com.hsp.common.limit.CallerPlaces.Kind;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.RecordingLoginCodeSender;
import com.hsp.common.testsupport.TestImages;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPhotos;
import com.hsp.common.testsupport.TestProxy;
import com.hsp.common.testsupport.TestProxy.Answer;
import com.hsp.people.entity.MemberStatus;
import com.jayway.jsonpath.JsonPath;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.testcontainers.containers.GenericContainer;

/**
 * AC-B004.14: the whole application with the settings of {@code infra/server} behind the real proxy. The limits per network address (F-025 AC-12.1, 12.2, 12.6) count the
 * real address of the caller, whatever he claims, through the proxy and straight to the port. Two callers with two real addresses: this computer, and a container.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT)
@DirtiesContext // the port and the container belong to this class
@ExtendWith(OutputCaptureExtension.class)
class ProxyLimitsIT extends AbstractIntegrationTest {

    private static final int PORT = freePort();
    private static final TestProxy PROXY = new TestProxy(PORT);
    /** Another caller, with a network address of its own. */
    private static final GenericContainer<?> OTHER = new GenericContainer<>(TestImages.PROXY).withCommand("sleep", "3600");

    @Autowired TestLogin login;
    @Autowired RecordingLoginCodeSender sender;
    @Autowired MutableClock clock;
    @Autowired HmacHasher hasher;
    private final JdbcTemplate owner = OwnerJdbc.template();

    private MobileNumber person;
    private int invented;

    @DynamicPropertySource
    static void likeAServer(DynamicPropertyRegistry registry) {
        PROXY.start();
        OTHER.start();
        registry.add("server.port", () -> PORT);
        registry.add("server.forward-headers-strategy", () -> "native");
        registry.add("server.tomcat.remoteip.remote-ip-header", () -> "X-Forwarded-For");
        registry.add("server.tomcat.remoteip.protocol-header", () -> "X-Forwarded-Proto");
        registry.add("server.tomcat.remoteip.internal-proxies", ProxyLimitsIT::addressOfTheProxy);
    }

    /** With Docker on Linux a container calls with its own address; Docker Desktop calls from this computer. */
    private static String addressOfTheProxy() {
        return System.getProperty("os.name").startsWith("Linux") ? PROXY.address() : "127.0.0.1";
    }

    private static int freePort() {
        try (ServerSocket s = new ServerSocket(0)) {
            return s.getLocalPort();
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    @AfterAll
    static void stop() {
        PROXY.stop();
        OTHER.stop();
    }

    @BeforeEach
    void setUp() {
        clean();
        person = member();
    }

    @AfterEach
    void clean() {
        clock.reset();
        for (String address : List.of(PROXY.gateway(), otherAddress(), directAddress(), addressOfTheProxy())) {
            owner.update("delete from login_code where address_hash = ?", hash(address));
            owner.update("delete from login_failure where address_hash = ?", hash(address));
        }
    }

    // ---- helpers ----

    private MobileNumber member() {
        MobileNumber m = TestLogin.randomMobile();
        login.member(login.society(), m, "Asha Test", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        return m;
    }

    private static String otherAddress() {
        return OTHER.getContainerInfo().getNetworkSettings().getNetworks().values().iterator().next().getIpAddress();
    }

    /**
     * An address of this computer that is not the one of the proxy: a caller straight to the port. Only one that a server really sees as the caller: Docker on Linux
     * rewrites the address of a call from this computer to one of its own bridges.
     */
    private static String directAddress() {
        try {
            for (NetworkInterface n : java.util.Collections.list(NetworkInterface.getNetworkInterfaces())) {
                for (InetAddress a : java.util.Collections.list(n.getInetAddresses())) {
                    if (n.isUp() && a instanceof Inet4Address && !a.isLoopbackAddress() && !a.isLinkLocalAddress() && isSeenAsItself(a)) {
                        return a.getHostAddress();
                    }
                }
            }
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        throw new IllegalStateException("this computer has no network address");
    }

    private static boolean isSeenAsItself(InetAddress address) throws java.io.IOException {
        try (ServerSocket server = new ServerSocket(0); Socket caller = new Socket(address, server.getLocalPort()); Socket seen = server.accept()) {
            return seen.getInetAddress().equals(address);
        }
    }

    private String hash(String address) {
        return hasher.hash("address:" + HmacHasher.addressKey(address));
    }

    /** Every way to claim an address, and a new address each time. */
    private String claims() {
        String a = "203.0.113." + (1 + ++invented % 250);
        return "\nX-Forwarded-For: " + a + "\nX-Forwarded-For: " + a + ", 198.51.100.4\nX-Real-IP: " + a + "\nForwarded: for=" + a + "\nTrue-Client-IP: " + a
                + "\nX-Client-IP: " + a + "\nCF-Connecting-IP: " + a;
    }

    private static byte[] json(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static String post(String path, byte[] body) {
        return "POST " + path + "\nContent-Type: application/json\nContent-Length: " + body.length;
    }

    private Answer code(MobileNumber m) throws Exception {
        byte[] body = json("{\"mobile\":\"" + m.e164() + "\"}");
        return PROXY.tls(TestProxy.API_HOST, post("/api/v1/auth/otp", body) + claims(), body);
    }

    private Answer straightToThePort(MobileNumber m) throws Exception {
        byte[] body = json("{\"mobile\":\"" + m.e164() + "\"}");
        try (Socket socket = new Socket(directAddress(), PORT)) {
            return TestProxy.exchange(socket, TestProxy.API_HOST, post("/api/v1/auth/otp", body) + claims() + "\nX-Forwarded-Proto: https", body);
        }
    }

    private Answer logIn(String request, MobileNumber m, String code) throws Exception {
        byte[] body = json("{\"codeRequestId\":\"" + request + "\",\"mobile\":\"" + m.e164() + "\",\"code\":\"" + code + "\",\"client\":\"WEB\"}");
        return PROXY.tls(TestProxy.API_HOST, post("/api/v1/auth/login", body) + claims(), body);
    }

    private int codeFromTheOther(MobileNumber m) throws Exception {
        return statusForTheOther("/api/v1/auth/otp", "--header 'Content-Type: application/json' --post-data '{\"mobile\":\"" + m.e164() + "\"}'");
    }

    /** Through the proxy from the other caller; the status. */
    private int statusForTheOther(String path, String options) throws Exception {
        String out = OTHER.execInContainer("sh", "-c", "grep -q hsp-servertest /etc/hosts || echo '" + PROXY.address() + " " + TestProxy.API_HOST + "' >> /etc/hosts; "
                + "wget -S -T 20 -O /dev/null --no-check-certificate --header 'X-Forwarded-For: 203.0.113.9' " + options + " https://" + TestProxy.API_HOST + path + " 2>&1").getStdout();
        java.util.regex.Matcher status = java.util.regex.Pattern.compile("HTTP/1\\.1 (\\d{3})").matcher(out);
        assertThat(status.find()).as(out).isTrue();
        return Integer.parseInt(status.group(1));
    }

    private int codesOf(String address) {
        return owner.queryForObject("select count(*) from login_code where address_hash = ?", Integer.class, hash(address));
    }

    private int failuresOf(String address) {
        return owner.queryForObject("select count(*) from login_failure where address_hash = ?", Integer.class, hash(address));
    }

    private void older(int codes, MobileNumber m, String address, Duration ago) {
        for (int i = 0; i < codes; i++) {
            Timestamp at = Timestamp.from(clock.instant().minus(ago));
            owner.update("insert into login_code (id, mobile_hash, address_hash, code_hash, deliverable, attempts, created_at, expires_at) values (?, ?, ?, ?, false, 0, ?, ?)",
                    UUID.randomUUID(), hasher.mobileHash(m), hash(address), hasher.hash("x" + UUID.randomUUID()), at, at);
        }
    }

    private void olderFailures(int n, String address, Duration ago) {
        for (int i = 0; i < n; i++) {
            owner.update("insert into login_failure (id, address_hash, created_at) values (gen_random_uuid(), ?, ?)", hash(address), Timestamp.from(clock.instant().minus(ago)));
        }
    }

    private static void refused(Answer a) {
        refused(a, "RATE_LIMITED");
    }

    private static void refused(Answer a, String code) {
        assertThat(a.status()).isEqualTo(429);
        assertThat((String) JsonPath.read(a.body(), "$.code")).isEqualTo(code);
        assertThat(a.header("Retry-After")).hasSize(1);
        assertThat(a.header("Strict-Transport-Security")).containsExactly("max-age=31536000");
    }

    // ---- tests ----

    /** F-025 AC-12.2: 3 codes of a number an hour for one address; a second caller has a count of his own. */
    @Test
    void theProxyTellsTheRealAddressAndAnInventedOneChangesNoCount() throws Exception {
        for (int i = 1; i <= 3; i++) {
            assertThat(code(person).status()).isEqualTo(202);
            assertThat(codesOf(PROXY.gateway())).isEqualTo(i);
            clock.advance(Duration.ofSeconds(61));
        }
        refused(code(person));
        assertThat(codesOf(addressOfTheProxy())).as("nobody has the address of the proxy").isEqualTo(addressOfTheProxy().equals(PROXY.gateway()) ? 3 : 0);
        for (int i = 1; i <= 250; i += 50) {
            assertThat(codesOf("203.0.113." + i)).isZero();
        }
        assertThat(codeFromTheOther(person)).isEqualTo(202);
        assertThat(codesOf(otherAddress())).isEqualTo(1);
        clock.advance(Duration.ofHours(1));
        assertThat(code(person).status()).isEqualTo(202);
    }

    /** F-025 AC-12.2: 5 codes of a number a day for one address. */
    @Test
    void theLimitOfADayForOneNumberAndOneAddressHolds() throws Exception {
        older(4, person, PROXY.gateway(), Duration.ofHours(5));
        assertThat(code(person).status()).isEqualTo(202);
        clock.advance(Duration.ofSeconds(61));
        refused(code(person));
    }

    /** F-025 AC-12.1: 60 seconds apart, 5 an hour and 10 a day for one number over all addresses, 30 an hour for one address over all numbers. */
    @Test
    void theOtherLimitsOfCodesHold() throws Exception {
        assertThat(code(person).status()).isEqualTo(202);
        refused(code(person)); // 60 seconds apart

        MobileNumber hour = member();
        older(5, hour, TestLogin.randomAddress(), Duration.ofMinutes(30));
        refused(code(hour));
        MobileNumber day = member();
        older(10, day, TestLogin.randomAddress(), Duration.ofHours(10));
        refused(code(day));

        older(28, TestLogin.randomMobile(), PROXY.gateway(), Duration.ofMinutes(10)); // with the one above: 29
        assertThat(code(member()).status()).isEqualTo(202);
        MobileNumber last = member();
        refused(code(last));
        assertThat(codeFromTheOther(last)).as("another caller is not refused").isEqualTo(202);
    }

    /** F-025 AC-12.6: 20 wrong codes an hour and 60 a day for one address. */
    @Test
    void theLimitsOfWrongCodesHold() throws Exception {
        for (int[] limit : new int[][] {{19, 30}, {59, 600}}) {
            clean();
            olderFailures(limit[0], PROXY.gateway(), Duration.ofMinutes(limit[1]));
            MobileNumber m = member();
            Answer asked = code(m);
            assertThat(asked.status()).isEqualTo(202);
            String request = JsonPath.read(asked.body(), "$.codeRequestId");
            String right = waitForCode(m);
            Answer wrong = logIn(request, m, right.equals("000000") ? "111111" : "000000");
            assertThat((String) JsonPath.read(wrong.body(), "$.code")).isEqualTo("OTP_INCORRECT");
            assertThat(failuresOf(PROXY.gateway())).isEqualTo(limit[0] + 1);
            refused(logIn(request, m, right), "TOO_MANY_WRONG_CODES"); // also with the right code
        }
    }

    private String waitForCode(MobileNumber m) throws InterruptedException {
        for (int i = 0; i < 100 && sender.lastCode(m).isEmpty(); i++) {
            Thread.sleep(50);
        }
        return sender.lastCode(m).orElseThrow();
    }

    /** Whoever reaches the port without the proxy is the caller himself, whatever he claims. On a server the port has no way from outside (smoke.sh). */
    @Test
    void straightToThePortAnInventedAddressChangesNothingEither() throws Exception {
        assertThat(directAddress()).isNotEqualTo(addressOfTheProxy());
        for (int i = 1; i <= 3; i++) {
            assertThat(straightToThePort(person).status()).isEqualTo(202);
            assertThat(codesOf(directAddress())).isEqualTo(i);
            clock.advance(Duration.ofSeconds(61));
        }
        assertThat(straightToThePort(person).status()).isEqualTo(429);
    }

    /** So many callers who do not finish what they began; more than the application has threads. */
    private static List<Socket> slowCallers(String head) throws Exception {
        List<Socket> all = new ArrayList<>();
        for (int i = 0; i < 230; i++) {
            Socket s = PROXY.open(TestProxy.API_HOST);
            all.add(s);
            TestProxy.send(s, TestProxy.API_HOST, head, new byte[] {'{'});
        }
        Thread.sleep(1_000);
        return all;
    }

    private static void close(List<Socket> sockets) throws java.io.IOException {
        for (Socket s : sockets) {
            s.close();
        }
    }

    private void othersAreAnsweredAtOnce() throws Exception {
        for (int i = 0; i < 3; i++) {
            long from = System.nanoTime();
            assertThat(PROXY.tls(TestProxy.API_HOST, "GET /api/v1/me", new byte[0]).status()).isEqualTo(401);
            assertThat(statusForTheOther("/api/v1/me", "")).isEqualTo(401);
            assertThat(Duration.ofNanos(System.nanoTime() - from)).isLessThan(Duration.ofSeconds(4));
        }
    }

    private static String file(LoggedIn who, int length) {
        return "POST /api/v1/notice-files\nAuthorization: " + who.bearer() + "\nContent-Type: multipart/form-data; boundary=x\nContent-Length: " + length;
    }

    /** SEC-G1-1: slow callers without a login keep nobody waiting, and a permitted file over a poor line arrives meanwhile. */
    @Test
    void slowCallersWithoutALoginDoNotStopTheApi() throws Exception {
        byte[] picture = TestPhotos.png(TestPhotos.noise(400, 300, java.awt.image.BufferedImage.TYPE_INT_RGB));
        byte[] start = "--x\r\nContent-Disposition: form-data; name=\"file\"; filename=\"a.png\"\r\nContent-Type: image/png\r\n\r\n".getBytes(StandardCharsets.US_ASCII);
        byte[] end = "\r\n--x--\r\n".getBytes(StandardCharsets.US_ASCII);
        assertThat(picture.length).as("a real file").isGreaterThan(300_000);
        LoggedIn manager = login.active(Set.of(Role.COMMITTEE_MEMBER));
        List<Socket> slow = slowCallers("POST /api/v1/auth/otp\nContent-Type: application/json\nContent-Length: 500");
        try (Socket upload = PROXY.open(TestProxy.API_HOST)) {
            TestProxy.send(upload, TestProxy.API_HOST, file(manager, start.length + picture.length + end.length), start);
            int piece = picture.length / 8 + 1;
            for (int sent = 0; sent < picture.length; sent += piece) {
                upload.getOutputStream().write(picture, sent, Math.min(piece, picture.length - sent));
                upload.getOutputStream().flush();
                Thread.sleep(1_000);
                if (sent == 0) {
                    othersAreAnsweredAtOnce();
                }
            }
            upload.getOutputStream().write(end);
            upload.getOutputStream().flush();
            assertThat(TestProxy.read(upload).status()).isEqualTo(201);
        } finally {
            close(slow);
        }
    }

    /** SEC-G1-1: with a login slow files take the places of files and no more. */
    @Test
    void slowFilesOfSomebodyLoggedInDoNotStopTheApi() throws Exception {
        List<Socket> slow = slowCallers(file(login.active(Set.of(Role.COMMITTEE_MEMBER)), 1_000_000));
        try {
            othersAreAnsweredAtOnce();
        } finally {
            close(slow);
        }
    }

    /** AC-B107.3: 40 slow files of one person take three places in the API and no more, and the file of another person is stored. */
    @Test
    void slowFilesOfOnePersonLeavePlacesForTheOthers(@Autowired CallerPlaces places) throws Exception {
        LoggedIn one = login.active(Set.of(Role.COMMITTEE_MEMBER));
        LoggedIn other = login.active(Set.of(Role.COMMITTEE_MEMBER));
        Caller caller = Caller.person(one.person().getId(), one.sessionId());
        List<Socket> slow = new ArrayList<>();
        try {
            for (int i = 0; i < 40; i++) {
                Socket s = PROXY.open(TestProxy.API_HOST);
                slow.add(s);
                TestProxy.send(s, TestProxy.API_HOST, file(one, 1_000_000), new byte[] {'-'});
                for (int n = 0; i < 3 && places.inUse(Kind.UPLOAD, caller) <= i; n++) { // the first three have their places before the fourth comes
                    assertThat(n).isLessThan(1000);
                    Thread.sleep(20);
                }
                assertThat(places.inUse(Kind.UPLOAD, caller)).isLessThanOrEqualTo(3);
            }
            for (Socket refused : slow.subList(3, 40)) { // the first three wait for their bodies
                refused(TestProxy.read(refused));
            }
            assertThat(places.inUse(Kind.UPLOAD, caller)).isEqualTo(3);
            byte[] picture = TestPhotos.jpeg(40, 30);
            byte[] start = "--x\r\nContent-Disposition: form-data; name=\"file\"; filename=\"a.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n".getBytes(StandardCharsets.US_ASCII);
            byte[] end = "\r\n--x--\r\n".getBytes(StandardCharsets.US_ASCII);
            byte[] body = java.nio.ByteBuffer.allocate(start.length + picture.length + end.length).put(start).put(picture).put(end).array();
            assertThat(PROXY.tls(TestProxy.API_HOST, file(other, body.length), body).status()).isEqualTo(201);
        } finally {
            close(slow);
        }
        for (int i = 0; places.inUse(Kind.UPLOAD, caller) > 0; i++) {
            assertThat(i).as("the places come back").isLessThan(1000);
            Thread.sleep(50);
        }
    }

    /**
     * AC-B120.2, .4: a crowd without a login has all the places of its network address. A person with a login behind the same address, a caller from another address and
     * the health check of the container, which asks from inside, are answered; so is the "who am I" that the proxy asks for a download of that person.
     */
    @Test
    void aCrowdWithoutALoginTakesNoPlaceOfAPersonOrOfTheHealthCheck(@Autowired CallerPlaces places) throws Exception {
        LoggedIn person = login.active(Set.of(Role.COMMITTEE_MEMBER));
        Caller crowd = Caller.address(hasher.networkHash(PROXY.gateway()));
        List<com.hsp.common.limit.PersonPlaces.Place> taken = java.util.Collections.synchronizedList(new ArrayList<>());
        AtomicBoolean on = new AtomicBoolean(true);
        List<Thread> waiting = new ArrayList<>();
        try {
            for (int i = 0; i < 4; i++) {
                taken.add(places.take(Kind.ORDINARY, crowd));
            }
            for (int i = 0; i < 46; i++) { // whoever waited too long asks again
                waiting.add(Thread.startVirtualThread(() -> {
                    while (on.get()) {
                        try {
                            places.take(Kind.ORDINARY, crowd).close();
                        } catch (com.hsp.common.error.HspException e) {
                            // all places are taken, as they should be
                        }
                    }
                }));
            }
            for (int round = 0; round < 3; round++) {
                Answer refused = PROXY.tls(TestProxy.API_HOST, "GET /api/v1/me", new byte[0]);
                for (int i = 0; refused.status() == 401 && i < 200; i++) { // one of the crowd was just asking again
                    refused = PROXY.tls(TestProxy.API_HOST, "GET /api/v1/me", new byte[0]);
                }
                refused(refused);
                assertThat((String) JsonPath.read(refused.body(), "$.limit")).isEqualTo("requests-at-a-time");
                assertThat(PROXY.tls(TestProxy.API_HOST, "GET /api/v1/me\nAuthorization: " + person.bearer(), new byte[0]).status()).as("a login behind the same address").isEqualTo(200);
                assertThat(PROXY.tls(TestProxy.API_HOST, "GET /api/v1/notices/" + java.util.UUID.randomUUID() + "/files/" + java.util.UUID.randomUUID() + "\nAuthorization: "
                        + person.bearer(), new byte[0]).status()).as("a file behind the question of the proxy").isEqualTo(404);
                assertThat(statusForTheOther("/api/v1/me", "")).as("another address").isEqualTo(401);
                try (Socket inside = new Socket("127.0.0.1", PORT)) {
                    TestProxy.send(inside, "127.0.0.1", "GET /actuator/health/readiness", new byte[0]);
                    assertThat(TestProxy.read(inside).status()).as("the health check").isEqualTo(200);
                }
            }
        } finally {
            on.set(false);
            taken.forEach(com.hsp.common.limit.PersonPlaces.Place::close);
            for (Thread t : waiting) {
                t.join();
            }
        }
    }

    /** SEC-G1-1: every address that gives out a stored file is in the list of the proxy. */
    @Test
    void theProxyKnowsEveryDownload(@Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mapping) throws Exception {
        List<String> downloads = mapping.getHandlerMethods().keySet().stream().filter(m -> m.getMethodsCondition().getMethods().contains(RequestMethod.GET))
                .flatMap(m -> m.getPathPatternsCondition().getPatternValues().stream()).filter(p -> p.matches(".*/(files|photos)/\\{\\w+}")).map(p -> p.replaceAll("\\{\\w+}", "*")).toList();
        java.util.regex.Matcher list = java.util.regex.Pattern.compile("@download \\{\\s*method GET HEAD\\s*path (.+)").matcher(Files.readString(Path.of("..", "infra", "server", "Caddyfile")));
        assertThat(list.find()).isTrue();
        assertThat(list.group(1).strip().split(" ")).containsExactlyInAnyOrderElementsOf(downloads);
    }

    /** AC-B004.18: the proxy answers, and the application writes no line about it. */
    @Test
    void aBodyThatIsTooLargeReachesNoCodeOfTheApplication(CapturedOutput log) throws Exception {
        Answer a = PROXY.tls(TestProxy.API_HOST, "POST /api/v1/auth/otp\nContent-Type: application/json\nContent-Length: 65537", new byte[0]);
        assertThat(a.status()).isEqualTo(413);
        assertThat(a.header("X-Request-Id")).isEmpty();
        assertThat(code(person).header("X-Request-Id")).as("the control: a request that arrives has one").hasSize(1);
        assertThat(log.getOut().lines().filter(l -> l.contains("request completed") && l.contains("/api/v1/auth/otp"))).hasSize(1);
        assertThatThrownBy(() -> PROXY.tls("other.hsp-servertest.localhost", "GET /", new byte[0])).as("no other name is served").isInstanceOf(java.io.IOException.class);
    }
}
