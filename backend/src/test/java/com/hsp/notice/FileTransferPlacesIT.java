package com.hsp.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.limit.CallerPlaces;
import com.hsp.common.limit.CallerPlaces.Caller;
import com.hsp.common.limit.CallerPlaces.Kind;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPhotos;
import com.hsp.common.testsupport.TestProxy;
import com.hsp.common.testsupport.TestProxy.Answer;
import com.hsp.common.testsupport.probe.StreamProbeController;
import com.jayway.jsonpath.JsonPath;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.mock.web.MockMultipartFile;

/**
 * B-107 (AC-B107.1, .2, .4, .6, .7) on the real server: one person has 3 uploads and 8 downloads at the same moment, the next one is refused before its body is
 * read, and the place comes back after every end. Nothing depends on the speed of the computer: a request is held open and the places are counted.
 */
@ExtendWith(OutputCaptureExtension.class)
class FileTransferPlacesIT extends NoticeApiSupport {

    private static final String REFUSED = "too many requests at the same time";

    @Autowired CallerPlaces places;
    @LocalServerPort int port;

    private final List<Socket> open = new ArrayList<>();
    private final ExecutorService threads = Executors.newCachedThreadPool();
    private LoggedIn manager;

    @BeforeEach
    void nobodyIsHere() throws Exception {
        StreamProbeController.go = new CountDownLatch(1);
        manager = manager();
        untilNobodyIsLeft();
    }

    @AfterEach
    void everythingEnds() throws IOException {
        StreamProbeController.go.countDown();
        threads.shutdownNow();
        for (Socket s : open) {
            s.close();
        }
    }

    private static Caller caller(LoggedIn who) {
        return Caller.person(who.person().getId(), who.sessionId());
    }

    private void until(LoggedIn who, Kind kind, int n) throws InterruptedException {
        for (int i = 0; places.inUse(kind, caller(who)) != n; i++) {
            assertThat(i).as("still %d places in use, not %d", places.inUse(kind, caller(who)), n).isLessThan(3000);
            Thread.sleep(10);
        }
    }

    private void untilNobodyIsLeft() throws InterruptedException {
        for (int i = 0; places.callers() != 0; i++) {
            assertThat(i).as("still %d callers with a place", places.callers()).isLessThan(3000);
            Thread.sleep(10);
        }
    }

    /** Sends the head and the first bytes, and leaves the connection open. */
    private Socket begin(String head, byte[] first) throws IOException {
        Socket s = new Socket("127.0.0.1", port);
        open.add(s);
        TestProxy.send(s, "localhost", head, first);
        return s;
    }

    private static String as(LoggedIn who, String line) {
        return line + "\nAuthorization: " + who.bearer();
    }

    /** An upload of a million bytes of which only the first arrives. */
    private Socket slowUpload(LoggedIn who) throws IOException {
        return begin(as(who, "POST " + FILES) + "\nContent-Type: multipart/form-data; boundary=x\nContent-Length: 1000000", new byte[] {'-'});
    }

    private static void refused(Answer a) {
        assertThat(a.status()).isEqualTo(429);
        assertThat((String) JsonPath.read(a.body(), "$.code")).isEqualTo("RATE_LIMITED");
        assertThat((String) JsonPath.read(a.body(), "$.limit")).isEqualTo("file-transfers");
        assertThat((Integer) JsonPath.read(a.body(), "$.retryAfterSeconds")).isEqualTo(5);
        assertThat((String) JsonPath.read(a.body(), "$.detail")).isEqualTo("Too many files at the same time. Please wait until one is finished and try again.");
        assertThat(a.header("Retry-After")).containsExactly("5");
        assertThat(a.header("X-Content-Type-Options")).containsExactly("nosniff");
    }

    private Answer wholeUpload(LoggedIn who) throws IOException {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.writeBytes("--x\r\nContent-Disposition: form-data; name=\"file\"; filename=\"a.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
        body.writeBytes(TestPhotos.jpeg(40, 30));
        body.writeBytes("\r\n--x--\r\n".getBytes(StandardCharsets.US_ASCII));
        return TestProxy.read(begin(as(who, "POST " + FILES) + "\nContent-Type: multipart/form-data; boundary=x\nContent-Length: " + body.size(), body.toByteArray()));
    }

    /** AC-B107.1, .4, .6: the body of the fourth never comes, and it is answered. Two sessions are one person; a large JSON body counts as a file. */
    @Test
    void theFourthUploadIsRefusedBeforeItsBodyAndAnotherPersonIsServed(CapturedOutput log) throws Exception {
        LoggedIn phone = again(manager);
        List<Socket> slow = List.of(slowUpload(manager), slowUpload(phone), begin(as(manager, "PUT /api/v1/opening-balances")
                + "\nContent-Type: application/json\nContent-Length: 500000", new byte[] {'{'}));
        until(manager, Kind.UPLOAD, 3);

        refused(TestProxy.read(slowUpload(manager)));
        refused(TestProxy.read(begin(as(phone, "PUT /api/v1/opening-balances") + "\nContent-Type: application/json\nContent-Length: 500000", new byte[] {'{'})));
        LoggedIn other = person(manager, "Asha Rao", Role.COMMITTEE_MEMBER);
        assertThat(wholeUpload(other).status()).as("another person").isEqualTo(201);
        assertThat(TestProxy.read(begin("POST " + FILES + "\nContent-Type: multipart/form-data; boundary=x\nContent-Length: 1000000", new byte[] {'-'})).status())
                .as("without a login").isEqualTo(401);
        fetch(manager, API).andExpect(status().isOk()); // no file
        assertThat(places.inUse(Kind.UPLOAD, caller(manager))).isEqualTo(3);

        List<String> lines = log.getAll().lines().filter(l -> l.contains(REFUSED)).toList();
        assertThat(lines).as("two refusals, one line").hasSize(1);
        assertThat(lines.getFirst()).contains(" WARN ", "limit=file-transfers", "person=" + manager.person().getId(), "session=" + manager.sessionId())
                .doesNotContain(manager.person().getName(), manager.person().getMobile().e164(), manager.person().getMobile().e164().substring(3), "127.0.0.1");

        slow.getFirst().close(); // a broken connection
        until(manager, Kind.UPLOAD, 2);
        assertThat(wholeUpload(manager).status()).isEqualTo(201);
        for (Socket s : slow) {
            s.close();
        }
        until(manager, Kind.UPLOAD, 0);
    }

    /** AC-B107.6: once in ten minutes for one person. */
    @Test
    void theLogNamesAPersonAgainAfterTenMinutes(CapturedOutput log) throws Exception {
        LoggedIn now = manager;
        for (int round = 1; round <= 3; round++) {
            List<Socket> slow = List.of(slowUpload(now), slowUpload(now), slowUpload(now));
            until(now, Kind.UPLOAD, 3);
            refused(TestProxy.read(slowUpload(now)));
            assertThat(log.getAll().lines().filter(l -> l.contains(REFUSED))).hasSize(round < 3 ? 1 : 2);
            for (Socket s : slow) {
                s.close();
            }
            until(now, Kind.UPLOAD, 0);
            clock.advance(Duration.ofMinutes(round == 1 ? 5 : 6));
            now = again(manager);
        }
    }

    /** AC-B107.2, .4 with a storage that does not answer. */
    @Test
    void theNinthDownloadIsRefusedAndTheOthersAreServed() throws Exception {
        String file = pdf(manager);
        String notice = published(manager, "fileIds", List.of(file));
        store.holdGets();
        List<Future<Integer>> eight = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            eight.add(threads.submit(() -> download(manager, notice, file).andReturn().getResponse().getStatus()));
        }
        until(manager, Kind.DOWNLOAD, 8);
        download(manager, notice, file).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.limit").value("file-transfers")).andExpect(header().string("Retry-After", "5"));
        send(manager, head(API + "/" + notice + "/files/" + file)).andExpect(status().isTooManyRequests());
        open(manager, notice).andExpect(status().isOk()); // the notice itself is no file
        send(manager, multipart(FILES).file(new MockMultipartFile("file", "a.jpg", "image/jpeg", TestPhotos.jpeg(40, 30)))).andExpect(status().isCreated()); // places of its own
        LoggedIn other = person(manager, "Asha Rao", Role.COMMITTEE_MEMBER);
        Future<Integer> served = threads.submit(() -> download(other, notice, file).andReturn().getResponse().getStatus());
        until(other, Kind.DOWNLOAD, 1);
        store.repair();
        assertThat(served.get(1, TimeUnit.MINUTES)).isEqualTo(200);
        for (Future<Integer> f : eight) {
            assertThat(f.get(1, TimeUnit.MINUTES)).isEqualTo(200);
        }
        until(manager, Kind.DOWNLOAD, 0);
        download(manager, notice, file).andExpect(status().isOk());
        download(manager, notice, UUID.randomUUID().toString()).andExpect(status().isNotFound());
        store.failOn(com.hsp.common.testsupport.FaultyObjectStore.Call.GET);
        download(manager, notice, file).andExpect(status().is5xxServerError());
        assertThat(places.callers()).as("a refusal and a failure give the place back").isZero();
    }

    /** AC-B107.4: an answer that another thread writes has its place until its real end. */
    @Test
    void aStreamedAnswerKeepsItsPlaceUntilItsEnd() throws Exception {
        Socket s = begin(as(manager, "GET /api/v1/_probe/async/photos/stream"), new byte[0]);
        until(manager, Kind.DOWNLOAD, 1);
        Thread.sleep(300); // the request thread has long been free
        assertThat(places.inUse(Kind.DOWNLOAD, caller(manager))).isEqualTo(1);
        StreamProbeController.go.countDown();
        assertThat(TestProxy.read(s).body()).hasSize(200);
        until(manager, Kind.DOWNLOAD, 0);

        StreamProbeController.go = new CountDownLatch(1);
        Socket later = begin(as(manager, "GET /api/v1/_probe/async/photos/later"), new byte[0]);
        until(manager, Kind.DOWNLOAD, 1);
        Thread.sleep(300);
        assertThat(places.inUse(Kind.DOWNLOAD, caller(manager))).isEqualTo(1);
        StreamProbeController.go.countDown();
        assertThat(TestProxy.read(later).body()).isEqualTo("later");
        until(manager, Kind.DOWNLOAD, 0);
    }

    @ParameterizedTest
    @ValueSource(strings = {"broken", "timeout"})
    void anAnswerThatFailsLaterGivesItsPlaceBack(String how) throws Exception {
        assertThat(TestProxy.read(begin(as(manager, "GET /api/v1/_probe/async/photos/" + how), new byte[0])).status()).isGreaterThanOrEqualTo(500);
        until(manager, Kind.DOWNLOAD, 0);
    }

    @Test
    void aCallerWhoGoesAwayInTheMiddleOfAnAnswerGivesItsPlaceBack() throws Exception {
        Socket s = begin(as(manager, "GET /api/v1/_probe/async/photos/endless"), new byte[0]);
        assertThat(s.getInputStream().readNBytes(100_000)).hasSize(100_000);
        assertThat(places.inUse(Kind.DOWNLOAD, caller(manager))).isEqualTo(1);
        s.close();
        until(manager, Kind.DOWNLOAD, 0);
    }

    /** AC-B107.7 (SEC-G1-5): the proxy knows one spelling of the address of a file, so the API must not know a second one. */
    @Test
    void anotherSpellingOfAnAddressGivesNoFile() throws Exception {
        String file = pdf(manager);
        String address = API + "/" + published(manager, "fileIds", List.of(file)) + "/files/";
        assertThat(TestProxy.read(begin(as(manager, "GET " + address + file), new byte[0])).status()).isEqualTo(200);
        for (String other : List.of(address + file + "/", address + "/" + file, address.substring(0, address.length() - 1) + "%2F" + file, address + file + "%2F",
                "/" + address + file, address.replace("/files/", "//files/") + file)) {
            Answer a = TestProxy.read(begin(as(manager, "GET " + other), new byte[0]));
            assertThat(a.status()).as(other).isBetween(400, 499);
            assertThat(a.body()).as(other).doesNotContain("%PDF");
        }
    }

    @Override
    protected LoggedIn manager() {
        return login.active(Set.of(Role.COMMITTEE_MEMBER, Role.TREASURER));
    }
}
