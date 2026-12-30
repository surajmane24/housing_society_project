package com.hsp.common.storage.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.storage.FileScanner.Result;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** B-065: the scan service of these tests is a script that does everything a broken one may do. Only the exact answer to the whole file is a clean result. */
@Timeout(60)
class ClamAvScannerTest {

    private static final byte[] LARGE = new byte[5 * 1024 * 1024];

    private interface Script {
        void play(Socket caller) throws Exception;
    }

    private ServerSocket server;
    private CompletableFuture<Void> played;

    @BeforeEach
    void open() throws IOException {
        server = new ServerSocket(0, 5, InetAddress.getLoopbackAddress());
    }

    @AfterEach
    void close() throws IOException {
        server.close();
    }

    private ClamAvScanner service(Script script, Duration answer) {
        played = CompletableFuture.runAsync(() -> {
            try (Socket caller = server.accept()) {
                script.play(caller);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        return new ClamAvScanner("127.0.0.1", server.getLocalPort(), Duration.ofSeconds(2), answer);
    }

    private ClamAvScanner service(Script script) {
        return service(script, Duration.ofSeconds(20));
    }

    /** Reads a question as the real service does, and gives the file. */
    private static byte[] question(Socket caller) throws IOException {
        DataInputStream in = new DataInputStream(caller.getInputStream());
        assertThat(new String(in.readNBytes(10), StandardCharsets.US_ASCII)).isEqualTo("zINSTREAM\0");
        java.io.ByteArrayOutputStream file = new java.io.ByteArrayOutputStream();
        for (int n = in.readInt(); n > 0; n = in.readInt()) {
            file.write(in.readNBytes(n));
        }
        return file.toByteArray();
    }

    private static void say(Socket caller, String text) throws IOException {
        OutputStream out = caller.getOutputStream();
        out.write(text.getBytes(StandardCharsets.US_ASCII));
        out.flush();
    }

    private static Script answer(String text) {
        return caller -> {
            question(caller);
            say(caller, text);
        };
    }

    @Test
    void theWholeFileIsSentAndACleanAnswerIsClean() throws Exception {
        new java.util.Random(7).nextBytes(LARGE);
        byte[][] seen = new byte[1][];
        assertThat(service(caller -> {
            seen[0] = question(caller);
            say(caller, "stream: O");
            Thread.sleep(50); // an answer may come in two parts
            say(caller, "K\0");
        }).scan(LARGE)).isEqualTo(Result.CLEAN);
        played.get(5, TimeUnit.SECONDS);
        assertThat(seen[0]).isEqualTo(LARGE);
    }

    @Test
    void aFindIsInfected() {
        assertThat(service(answer("stream: Eicar-Signature FOUND\0")).scan(LARGE)).isEqualTo(Result.INFECTED);
    }

    /** Nonsense, errors, half answers and answers with something behind them. None of them is a clean file. */
    @ParameterizedTest
    @ValueSource(strings = {"", "\0", "OK\0", "stream: OK", "stream: O", "stream: OK\n", "stream: OK\0\0", "stream: OK\0stream: Eicar FOUND\0", "stream: OK \0", " stream: OK\0", "stream: ok\0",
            "stream: OK\r\n\0", "INSTREAM size limit exceeded. ERROR\0", "stream: Can't allocate memory ERROR\0", "UNKNOWN COMMAND\0", "PONG\0", "HTTP/1.1 200 OK\r\n\r\n", "FOUND\0"})
    void everythingElseIsNoResult(String said) {
        assertThat(service(answer(said)).scan(new byte[100])).isEqualTo(Result.NOT_AVAILABLE);
    }

    @Test
    void anAnswerWithoutAnEndIsNoResult() {
        assertThat(service(answer("stream: OK".repeat(1000))).scan(new byte[100])).isEqualTo(Result.NOT_AVAILABLE);
    }

    /** "Clean" about a file that the service has not seen to its end. */
    @Test
    void anAnswerBeforeTheWholeFileIsNoResult() {
        assertThat(service(caller -> {
            caller.getInputStream().readNBytes(1000);
            say(caller, "stream: OK\0");
            Thread.sleep(500);
        }).scan(LARGE)).isEqualTo(Result.NOT_AVAILABLE);
    }

    @Test
    void aServiceThatEndsHalfWayIsNoResult() {
        assertThat(service(caller -> caller.getInputStream().readNBytes(100_000)).scan(LARGE)).isEqualTo(Result.NOT_AVAILABLE);
        assertThat(service(caller -> {}).scan(LARGE)).as("at once").isEqualTo(Result.NOT_AVAILABLE);
    }

    /** The time limit is one for the whole question: it also ends a service that takes nothing, says nothing, or sends a byte now and then. */
    @Test
    void aServiceThatStopsHoldsNobodyLongerThanTheTimeLimit() {
        Duration limit = Duration.ofMillis(400);
        for (Script stops : new Script[] {
            caller -> Thread.sleep(3000),
            caller -> {
                question(caller);
                Thread.sleep(3000);
            },
            caller -> {
                question(caller);
                for (int i = 0; i < 30; i++) {
                    say(caller, "s");
                    Thread.sleep(100);
                }
            }}) {
            long start = System.nanoTime();
            assertThat(service(stops, limit).scan(LARGE)).isEqualTo(Result.NOT_AVAILABLE);
            assertThat(Duration.ofNanos(System.nanoTime() - start)).isGreaterThanOrEqualTo(limit).isLessThan(Duration.ofMillis(2800));
        }
    }

    @Test
    void aServiceThatIsNotThereIsNoResult() throws IOException {
        int port = server.getLocalPort();
        server.close();
        for (String host : new String[] {"127.0.0.1", "", "no-such-host.invalid"}) {
            ClamAvScanner scanner = new ClamAvScanner(host, port);
            assertThat(scanner.scan(new byte[10])).as(host).isEqualTo(Result.NOT_AVAILABLE);
            assertThat(scanner.answers()).as(host).isFalse();
        }
    }

    @Test
    void aWaitingThreadCanBeEnded() throws Exception {
        ClamAvScanner scanner = service(caller -> Thread.sleep(3000));
        CompletableFuture<Result> result = new CompletableFuture<>();
        Thread asks = Thread.ofPlatform().start(() -> result.complete(scanner.scan(LARGE)));
        Thread.sleep(200);
        asks.interrupt();
        assertThat(result.get(2, TimeUnit.SECONDS)).isEqualTo(Result.NOT_AVAILABLE);
    }

    @Test
    void theQuestionOfTheStart() throws Exception {
        assertThat(service(caller -> {
            assertThat(new String(caller.getInputStream().readNBytes(6), StandardCharsets.US_ASCII)).isEqualTo("zPING\0");
            say(caller, "PONG\0");
        }).answers()).isTrue();
        played.get(5, TimeUnit.SECONDS);
        assertThat(service(caller -> say(caller, "PANG\0")).answers()).isFalse();
    }

    /** The limits of the design (13.7 row 8): together they fit into the 150 seconds of the proxy. */
    @Test
    void theTimeLimits() {
        assertThat(ClamAvScanner.CONNECT).isEqualTo(Duration.ofSeconds(2));
        assertThat(ClamAvScanner.ANSWER).isEqualTo(Duration.ofSeconds(30));
    }

    @Test
    void theStandInKnowsTheTestFileOnly() {
        EicarStubScanner stub = new EicarStubScanner();
        assertThat(stub.scan(com.hsp.common.testsupport.TestPhotos.infectedPdf("x"))).isEqualTo(Result.INFECTED);
        assertThat(stub.scan(com.hsp.common.testsupport.TestPhotos.pdf("x"))).isEqualTo(Result.CLEAN);
        assertThat(stub.answers()).isTrue();
    }
}
