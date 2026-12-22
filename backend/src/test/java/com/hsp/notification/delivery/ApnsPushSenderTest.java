package com.hsp.notification.delivery;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.testsupport.MutableClock;
import com.hsp.notification.api.ChannelSender.SendResult;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.api.Priority;
import com.hsp.notification.delivery.FakeHttpServer.Answer;
import com.hsp.notification.delivery.PushSender.PushMessage;
import com.hsp.notification.device.DeviceRegistration;
import com.hsp.notification.device.DeviceRegistration.Platform;
import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jwt.SignedJWT;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * T-C3 (design 5.7, 13.2): {@link ApnsPushSender} against a local fake APNs. AC-7.2 (iOS), AC-7.5 (gone phone), AC-7.8 (payload),
 * AC-8.2/8.3 (temporary versus permanent), AC-8.6 (time limits), C-8 / AC-18.3 (no token, text, JWT or answer in the log).
 */
@ExtendWith(OutputCaptureExtension.class)
class ApnsPushSenderTest {

    static final String PHONE_TOKEN = "a1b2c3d4e5f60718293a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f90";
    static final String SEND = "/3/device/" + PHONE_TOKEN;
    static final String TOPIC = "in.hsp.app";

    @TempDir Path dir;
    FakeHttpServer fake;
    KeyPair keys;
    MutableClock clock = new MutableClock();
    JsonMapper json = JsonMapper.builder().build();
    final DeviceRegistration phone = new DeviceRegistration(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), Platform.IOS,
            PHONE_TOKEN, "en");

    @BeforeEach
    void start() throws Exception {
        fake = new FakeHttpServer();
        KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
        g.initialize(new ECGenParameterSpec("secp256r1"));
        keys = g.generateKeyPair();
    }

    @AfterEach
    void stop() {
        fake.close();
    }

    private Path keyFile() throws Exception {
        Path file = dir.resolve("AuthKey_KEY123.p8");
        Files.writeString(file, "-----BEGIN PRIVATE KEY-----\n" + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(keys.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----\n");
        return file;
    }

    private ApnsPushSender sender(String baseUrl, Duration readTimeout) throws Exception {
        PushProperties p = new PushProperties("providers", null, new PushProperties.Apns(keyFile().toString(), "KEY123", "TEAM456", TOPIC, baseUrl,
                false), Duration.ofSeconds(2), readTimeout, null, null);
        return new ApnsPushSender(p, json, clock);
    }

    private ApnsPushSender sender() throws Exception {
        return sender(fake.url(), Duration.ofSeconds(5));
    }

    private static PushMessage message(Priority p) {
        return new PushMessage("Payment recorded: ₹1,500.00", "Your payment for A-101 was recorded.", UUID.fromString(
                "11111111-2222-3333-4444-555555555555"), p);
    }

    /** AC-7.2, AC-7.8: POST /3/device/{token}; topic, alert type, priority 5 / 10 (Urgent); only the alert and the Inbox item id. */
    @Test
    void requestHasTheDocumentedHeadersAndOnlyTitleBodyAndItemId() throws Exception {
        fake.answer(SEND, Answer.of(200, ""));
        ApnsPushSender s = sender();
        assertThat(s.isSetUp()).isTrue();
        assertThat(s.handles(DeviceRegistration.Provider.APNS)).isTrue();
        assertThat(s.handles(DeviceRegistration.Provider.FCM)).isFalse();
        assertThat(s.send(phone, message(Priority.NORMAL))).isEqualTo(SendResult.accepted());
        assertThat(s.send(phone, message(Priority.URGENT))).isEqualTo(SendResult.accepted());

        List<FakeHttpServer.Request> sent = fake.requests(SEND);
        assertThat(sent).hasSize(2);
        FakeHttpServer.Request first = sent.get(0);
        assertThat(first.method()).isEqualTo("POST");
        assertThat(first.path()).isEqualTo(SEND);
        assertThat(first.header("apns-topic")).isEqualTo(TOPIC);
        assertThat(first.header("apns-push-type")).isEqualTo("alert");
        assertThat(first.header("apns-priority")).isEqualTo("5");
        assertThat(sent.get(1).header("apns-priority")).isEqualTo("10");
        JsonNode root = json.readTree(first.body());
        assertThat(root.propertyNames()).containsExactlyInAnyOrder("aps", "inboxItemId");
        assertThat(root.get("inboxItemId").asString()).isEqualTo("11111111-2222-3333-4444-555555555555");
        assertThat(root.get("aps").propertyNames()).containsExactlyInAnyOrder("alert", "sound");
        assertThat(root.get("aps").get("alert").propertyNames()).containsExactlyInAnyOrder("title", "body");
        assertThat(root.get("aps").get("alert").get("title").asString()).isEqualTo("Payment recorded: ₹1,500.00");
        assertThat(root.get("aps").get("alert").get("body").asString()).isEqualTo("Your payment for A-101 was recorded.");
    }

    /** Hostile texts stay JSON strings; no Inbox item → no id. */
    @Test
    void hostileTextsStayInsideTheirJsonStrings() throws Exception {
        fake.answer(SEND, Answer.of(200, ""));
        String title = "\"},\"aps\":{\"content-available\":1},\"x\":{\"a\":\"\\";
        String body = "Line1\nLine2 </script> {flat} $1 \u202Etxt";
        sender().send(phone, new PushMessage(title, body, null, Priority.NORMAL));
        JsonNode root = json.readTree(fake.requests(SEND).get(0).body());
        assertThat(root.propertyNames()).containsExactly("aps");
        assertThat(root.get("aps").get("alert").get("title").asString()).isEqualTo(title);
        assertThat(root.get("aps").get("alert").get("body").asString()).isEqualTo(body);
    }

    /** Token authentication: ES256 with the key id, iss = team, iat; kept 40 minutes, then made again. */
    @Test
    void providerTokenIsAnEs256JwtKeptForFortyMinutes() throws Exception {
        fake.answer(SEND, Answer.of(200, ""));
        ApnsPushSender s = sender();
        s.send(phone, message(Priority.NORMAL));
        s.send(phone, message(Priority.NORMAL));
        List<FakeHttpServer.Request> sent = fake.requests(SEND);
        String auth = sent.get(0).header("authorization");
        assertThat(auth).startsWith("bearer ");
        assertThat(sent.get(1).header("authorization")).isEqualTo(auth);
        SignedJWT jwt = SignedJWT.parse(auth.substring("bearer ".length()));
        assertThat(jwt.verify(new ECDSAVerifier((ECPublicKey) keys.getPublic()))).isTrue();
        assertThat(jwt.getHeader().getAlgorithm().getName()).isEqualTo("ES256");
        assertThat(jwt.getHeader().getKeyID()).isEqualTo("KEY123");
        assertThat(jwt.getJWTClaimsSet().getIssuer()).isEqualTo("TEAM456");
        assertThat(jwt.getJWTClaimsSet().getIssueTime()).isNotNull();

        clock.advance(Duration.ofMinutes(39));
        s.send(phone, message(Priority.NORMAL));
        assertThat(fake.requests(SEND).get(2).header("authorization")).isEqualTo(auth);
        clock.advance(Duration.ofMinutes(1));
        s.send(phone, message(Priority.NORMAL));
        assertThat(fake.requests(SEND).get(3).header("authorization")).as("new token after 40 minutes").isNotEqualTo(auth);
    }

    /** AC-7.5, AC-8.2, AC-8.3: each APNs answer is mapped to one result; only "surely not sent" is temporary. */
    @Test
    void answersAreMappedTemporaryOnlyWhenSurelyNotSent() throws Exception {
        ApnsPushSender s = sender();
        Object[][] cases = {
                {410, "{\"reason\":\"Unregistered\",\"timestamp\":1700000000000}", SendResult.permanent(DeliveryReason.DEVICE_NOT_REGISTERED)},
                {400, "{\"reason\":\"BadDeviceToken\"}", SendResult.permanent(DeliveryReason.DEVICE_NOT_REGISTERED)},
                {400, "{\"reason\":\"DeviceTokenNotForTopic\"}", SendResult.permanent(DeliveryReason.DEVICE_NOT_REGISTERED)},
                {400, "{\"reason\":\"PayloadTooLarge\"}", SendResult.permanent(DeliveryReason.PROVIDER_ERROR)},
                {413, "{\"reason\":\"PayloadTooLarge\"}", SendResult.permanent(DeliveryReason.PROVIDER_ERROR)},
                {403, "{\"reason\":\"InvalidProviderToken\"}", SendResult.permanent(DeliveryReason.PROVIDER_ERROR)},
                {429, "{\"reason\":\"TooManyRequests\"}", SendResult.temporary(DeliveryReason.PROVIDER_BUSY)},
                {500, "{\"reason\":\"InternalServerError\"}", SendResult.temporary(DeliveryReason.PROVIDER_BUSY)},
                {503, "not json at all", SendResult.temporary(DeliveryReason.PROVIDER_BUSY)},
                {302, "", SendResult.permanent(DeliveryReason.PROVIDER_ERROR)}};
        for (Object[] c : cases) {
            fake.answer(SEND, Answer.of((Integer) c[0], (String) c[1]));
            assertThat(s.send(phone, message(Priority.NORMAL))).as("HTTP %s %s", c[0], c[1]).isEqualTo(c[2]);
        }
    }

    /** 403 ExpiredProviderToken: the JWT is made again for the next push; one ERROR line with the code, never the answer. */
    @Test
    void expiredProviderTokenIsMadeAgainAndLoggedOnce(CapturedOutput output) throws Exception {
        ApnsPushSender s = sender();
        fake.answer(SEND, Answer.of(403, "{\"reason\":\"ExpiredProviderToken\",\"secret\":\"answer-secret\"}"), Answer.of(200, ""));
        assertThat(s.send(phone, message(Priority.NORMAL))).isEqualTo(SendResult.permanent(DeliveryReason.PROVIDER_ERROR));
        assertThat(s.send(phone, message(Priority.NORMAL))).isEqualTo(SendResult.accepted());
        List<FakeHttpServer.Request> sent = fake.requests(SEND);
        assertThat(sent.get(1).header("authorization")).isNotEqualTo(sent.get(0).header("authorization"));
        assertThat(output.getAll()).contains("APNs refused the server's key (HTTP 403, ExpiredProviderToken)").doesNotContain("answer-secret");
    }

    /** AC-8.6 + R-1: no answer within the read limit after the request went out → permanent TIMEOUT (never twice). */
    @Test
    void noAnswerInTimeIsPermanentBecauseItMayHaveBeenSent() throws Exception {
        fake.answer(SEND, Answer.of(200, "").slow(2_000));
        ApnsPushSender s = sender(fake.url(), Duration.ofMillis(300));
        long start = System.nanoTime();
        assertThat(s.send(phone, message(Priority.NORMAL))).isEqualTo(SendResult.permanent(DeliveryReason.TIMEOUT));
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofMillis(1_500));
    }

    /** No connection: nothing was sent, so it is temporary. */
    @Test
    void noConnectionIsTemporary() throws Exception {
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }
        assertThat(sender("http://127.0.0.1:" + closedPort, Duration.ofSeconds(2)).send(phone, message(Priority.NORMAL)))
                .isEqualTo(SendResult.temporary(DeliveryReason.NO_CONNECTION));
    }

    /** HSP_APNS_PRODUCTION picks the host; without an override the sandbox is used. */
    @Test
    void hostByProductionSetting() throws Exception {
        PushProperties sandbox = new PushProperties("providers", null, new PushProperties.Apns(keyFile().toString(), "K", "T", TOPIC, null, false),
                null, null, null, null);
        PushProperties production = new PushProperties("providers", null, new PushProperties.Apns(keyFile().toString(), "K", "T", TOPIC, " ", true),
                null, null, null, null);
        assertThat(new ApnsPushSender(sandbox, json, clock).baseUrl()).isEqualTo("https://api.sandbox.push.apple.com");
        assertThat(new ApnsPushSender(production, json, clock).baseUrl()).isEqualTo("https://api.push.apple.com");
    }

    /** AC-19.1/19.2: nothing set → APNs off quietly; some settings, a bad or a missing key → off with one line without the content. */
    @Test
    void missingOrBadKeyMeansOff(CapturedOutput output) throws Exception {
        ApnsPushSender none = new ApnsPushSender(new PushProperties("providers", null, null, null, null, null, null), json, clock);
        assertThat(none.isSetUp()).isFalse();
        assertThat(none.send(phone, message(Priority.NORMAL))).isEqualTo(SendResult.permanent(DeliveryReason.NOT_SET_UP));
        assertThat(output.getAll()).doesNotContain("APNs is off");

        ApnsPushSender partial = new ApnsPushSender(new PushProperties("providers", null, new PushProperties.Apns(keyFile().toString(), "K", null,
                TOPIC, null, false), null, null, null, null), json, clock);
        assertThat(partial.isSetUp()).isFalse();
        assertThat(output.getAll()).contains("APNs is off: set all of");

        Path bad = dir.resolve("bad.p8");
        Files.writeString(bad, "-----BEGIN PRIVATE KEY-----\nnot-a-key-secret\n-----END PRIVATE KEY-----\n");
        assertThat(new ApnsPushSender(new PushProperties("providers", null, new PushProperties.Apns(bad.toString(), "K", "T", TOPIC, null, false),
                null, null, null, null), json, clock).isSetUp()).isFalse();
        assertThat(new ApnsPushSender(new PushProperties("providers", null, new PushProperties.Apns(dir.resolve("absent.p8").toString(), "K", "T",
                TOPIC, null, false), null, null, null, null), json, clock).isSetUp()).isFalse();
        assertThat(output.getAll()).contains("APNs is off: the key file cannot be read").doesNotContain("not-a-key-secret");
    }

    /** C-8, trap 9, AC-18.3: the log never has the phone token, the texts, the JWT or an answer body. */
    @Test
    void theLogNeverHasTokenTextJwtOrAnswer(CapturedOutput output) throws Exception {
        ApnsPushSender s = sender(fake.url(), Duration.ofMillis(300));
        fake.answer(SEND, Answer.of(200, "answer-body-secret"), Answer.of(410, "{\"reason\":\"Unregistered\",\"x\":\"answer-body-secret\"}"),
                Answer.of(500, "answer-body-secret"), Answer.of(403, "{\"reason\":\"answer-body-secret\"}"), Answer.of(200, "").slow(1_000));
        for (int i = 0; i < 6; i++) {
            s.send(phone, message(Priority.NORMAL));
        }
        String jwt = fake.requests(SEND).get(0).header("authorization").substring("bearer ".length());
        assertThat(output.getAll()).doesNotContain(PHONE_TOKEN).doesNotContain(jwt).doesNotContain("answer-body-secret")
                .doesNotContain("Payment recorded").doesNotContain("was recorded");
    }
}
