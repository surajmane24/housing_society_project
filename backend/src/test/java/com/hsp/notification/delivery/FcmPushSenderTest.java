package com.hsp.notification.delivery;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.testsupport.MutableClock;
import com.hsp.notification.api.ChannelSender.Outcome;
import com.hsp.notification.api.ChannelSender.SendResult;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.api.Priority;
import com.hsp.notification.delivery.FakeHttpServer.Answer;
import com.hsp.notification.delivery.PushSender.PushMessage;
import com.hsp.notification.device.DeviceRegistration;
import com.hsp.notification.device.DeviceRegistration.Platform;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.SignedJWT;
import java.net.ServerSocket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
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
 * T-C2 (design 5.7, 13.2): {@link FcmPushSender} against a local fake FCM and token endpoint. AC-7.5 (unregistered), AC-7.8 (payload),
 * AC-8.2/8.3 (temporary versus permanent), AC-8.6 (time limits), slice A observation 3 (never temporary when it may have been
 * delivered), C-8 / AC-18.3 (no token, text or answer in the log).
 */
@ExtendWith(OutputCaptureExtension.class)
class FcmPushSenderTest {

    static final String SEND = "/v1/projects/hsp-demo/messages:send";
    static final String TOKEN_PATH = "/token";
    static final String PHONE_TOKEN = "dXq1:APA91bPhoneTokenSecret_0123456789";
    static final String ACCESS = "ya29.secret-access-token";

    @TempDir Path dir;
    FakeHttpServer fake;
    KeyPair keys;
    MutableClock clock = new MutableClock();
    JsonMapper json = JsonMapper.builder().build();
    final DeviceRegistration phone = new DeviceRegistration(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), Platform.ANDROID,
            PHONE_TOKEN, "en");

    @BeforeEach
    void start() throws Exception {
        fake = new FakeHttpServer();
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
        g.initialize(2048);
        keys = g.generateKeyPair();
        fake.answer(TOKEN_PATH, Answer.of(200, "{\"access_token\":\"" + ACCESS + "\",\"expires_in\":3599,\"token_type\":\"Bearer\"}"));
    }

    @AfterEach
    void stop() {
        fake.close();
    }

    private Path credentials(String tokenUri) throws Exception {
        String pem = "-----BEGIN PRIVATE KEY-----\n" + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(keys.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----\n";
        Path file = dir.resolve("service-account.json");
        Files.writeString(file, json.writeValueAsString(Map.of("type", "service_account", "project_id", "hsp-demo", "private_key_id", "kid-1",
                "private_key", pem, "client_email", "push@hsp-demo.iam.gserviceaccount.com", "token_uri", tokenUri)));
        return file;
    }

    private FcmPushSender sender(Duration readTimeout) throws Exception {
        PushProperties p = new PushProperties("providers", new PushProperties.Fcm(null, credentials(fake.url() + TOKEN_PATH).toString(), fake.url()),
                null, Duration.ofSeconds(2), readTimeout, null, null);
        return new FcmPushSender(p, json, clock);
    }

    private FcmPushSender sender() throws Exception {
        return sender(Duration.ofSeconds(5));
    }

    private static PushMessage message(Priority p) {
        return new PushMessage("Payment recorded: ₹1,500.00", "Your payment for A-101 was recorded.", UUID.fromString(
                "11111111-2222-3333-4444-555555555555"), p);
    }

    /** AC-7.8: the push carries only the token, the title, the body and the Inbox item id; Android priority NORMAL / HIGH (Urgent). */
    @Test
    void payloadOnlyTitleBodyAndItemId() throws Exception {
        fake.answer(SEND, Answer.of(200, "{\"name\":\"projects/hsp-demo/messages/0:1\"}"));
        FcmPushSender s = sender();
        assertThat(s.isSetUp()).isTrue();
        assertThat(s.send(phone, message(Priority.NORMAL))).isEqualTo(SendResult.accepted());
        assertThat(s.send(phone, message(Priority.URGENT))).isEqualTo(SendResult.accepted());

        List<FakeHttpServer.Request> sent = fake.requests(SEND);
        assertThat(sent).hasSize(2);
        JsonNode m = json.readTree(sent.get(0).body()).get("message");
        assertThat(json.readTree(sent.get(0).body()).propertyNames()).containsExactly("message");
        assertThat(m.propertyNames()).containsExactlyInAnyOrder("token", "notification", "data", "android");
        assertThat(m.get("token").asString()).isEqualTo(PHONE_TOKEN);
        assertThat(m.get("notification").propertyNames()).containsExactlyInAnyOrder("title", "body");
        assertThat(m.get("notification").get("title").asString()).isEqualTo("Payment recorded: ₹1,500.00");
        assertThat(m.get("notification").get("body").asString()).isEqualTo("Your payment for A-101 was recorded.");
        assertThat(m.get("data").propertyNames()).containsExactly("inboxItemId");
        assertThat(m.get("data").get("inboxItemId").asString()).isEqualTo("11111111-2222-3333-4444-555555555555");
        assertThat(m.get("android").propertyNames()).containsExactly("priority");
        assertThat(m.get("android").get("priority").asString()).isEqualTo("NORMAL");
        assertThat(json.readTree(sent.get(1).body()).get("message").get("android").get("priority").asString()).isEqualTo("HIGH");
        assertThat(sent.get(0).header("Authorization")).isEqualTo("Bearer " + ACCESS);
        assertThat(sent.get(0).method()).isEqualTo("POST");
    }

    /** Hostile texts stay JSON strings (quotes, backslashes, line breaks, braces): nothing breaks out of the payload. */
    @Test
    void hostileTextsStayInsideTheirJsonStrings() throws Exception {
        fake.answer(SEND, Answer.of(200, "{}"));
        String title = "\"},\"token\":\"other\",\"x\":{\"a\":\"\\";
        String body = "Line1\nLine2 </script> {flat} $1 \u202Etxt";
        sender().send(phone, new PushMessage(title, body, null, Priority.NORMAL));
        JsonNode m = json.readTree(fake.requests(SEND).get(0).body()).get("message");
        assertThat(m.get("token").asString()).isEqualTo(PHONE_TOKEN);
        assertThat(m.get("notification").get("title").asString()).isEqualTo(title);
        assertThat(m.get("notification").get("body").asString()).isEqualTo(body);
        assertThat(m.get("data").propertyNames()).as("no Inbox item: no data").isEmpty();
    }

    /** Google's documented service-account JWT: RS256 with the key id, iss, aud = token URI, scope, one hour; the token is cached. */
    @Test
    void accessTokenIsASignedJwtAndIsCachedUntilFiveMinutesBeforeItRunsOut() throws Exception {
        fake.answer(SEND, Answer.of(200, "{}"));
        FcmPushSender s = sender();
        s.send(phone, message(Priority.NORMAL));
        s.send(phone, message(Priority.NORMAL));
        assertThat(fake.requests(TOKEN_PATH)).hasSize(1);

        FakeHttpServer.Request tokenRequest = fake.requests(TOKEN_PATH).get(0);
        assertThat(tokenRequest.header("Content-Type")).startsWith("application/x-www-form-urlencoded");
        Map<String, String> form = new java.util.HashMap<>();
        for (String pair : tokenRequest.body().split("&")) {
            String[] kv = pair.split("=", 2);
            form.put(kv[0], URLDecoder.decode(kv[1], StandardCharsets.UTF_8));
        }
        assertThat(form.get("grant_type")).isEqualTo("urn:ietf:params:oauth:grant-type:jwt-bearer");
        SignedJWT jwt = SignedJWT.parse(form.get("assertion"));
        assertThat(jwt.verify(new RSASSAVerifier((RSAPublicKey) keys.getPublic()))).isTrue();
        assertThat(jwt.getHeader().getAlgorithm().getName()).isEqualTo("RS256");
        assertThat(jwt.getHeader().getKeyID()).isEqualTo("kid-1");
        var claims = jwt.getJWTClaimsSet();
        assertThat(claims.getIssuer()).isEqualTo("push@hsp-demo.iam.gserviceaccount.com");
        assertThat(claims.getAudience()).containsExactly(fake.url() + TOKEN_PATH);
        assertThat(claims.getStringClaim("scope")).isEqualTo("https://www.googleapis.com/auth/firebase.messaging");
        assertThat(Duration.between(claims.getIssueTime().toInstant(), claims.getExpirationTime().toInstant())).isEqualTo(Duration.ofHours(1));

        clock.advance(Duration.ofMinutes(54)); // 3,599 s - 5 min margin
        s.send(phone, message(Priority.NORMAL));
        assertThat(fake.requests(TOKEN_PATH)).hasSize(1);
        clock.advance(Duration.ofMinutes(1));
        s.send(phone, message(Priority.NORMAL));
        assertThat(fake.requests(TOKEN_PATH)).as("new token within 5 minutes of the end").hasSize(2);
    }

    /** AC-7.5, AC-8.2, AC-8.3: each FCM answer is mapped to one result; only "surely not sent" is temporary. */
    @Test
    void answersAreMappedTemporaryOnlyWhenSurelyNotSent() throws Exception {
        FcmPushSender s = sender();
        Object[][] cases = {
                {404, "{\"error\":{\"code\":404,\"status\":\"NOT_FOUND\",\"details\":[{\"@type\":\"type.googleapis.com/google.firebase.fcm.v1.FcmError\",\"errorCode\":\"UNREGISTERED\"}]}}",
                        SendResult.permanent(DeliveryReason.DEVICE_NOT_REGISTERED)},
                {400, "{\"error\":{\"code\":400,\"message\":\"The registration token is not a valid FCM registration token\",\"status\":\"INVALID_ARGUMENT\"}}",
                        SendResult.permanent(DeliveryReason.DEVICE_NOT_REGISTERED)},
                {400, "{\"error\":{\"code\":400,\"message\":\"Invalid JSON payload received.\",\"status\":\"INVALID_ARGUMENT\"}}",
                        SendResult.permanent(DeliveryReason.PROVIDER_ERROR)},
                {403, "{\"error\":{\"code\":403,\"status\":\"PERMISSION_DENIED\",\"details\":[{\"errorCode\":\"SENDER_ID_MISMATCH\"}]}}",
                        SendResult.permanent(DeliveryReason.PROVIDER_ERROR)},
                {429, "{\"error\":{\"status\":\"RESOURCE_EXHAUSTED\",\"details\":[{\"errorCode\":\"QUOTA_EXCEEDED\"}]}}",
                        SendResult.temporary(DeliveryReason.PROVIDER_BUSY)},
                {500, "{\"error\":{\"status\":\"INTERNAL\"}}", SendResult.temporary(DeliveryReason.PROVIDER_BUSY)},
                {503, "not json at all", SendResult.temporary(DeliveryReason.PROVIDER_BUSY)},
                {302, "", SendResult.permanent(DeliveryReason.PROVIDER_ERROR)}};
        for (Object[] c : cases) {
            fake.answer(SEND, Answer.of((Integer) c[0], (String) c[1]));
            assertThat(s.send(phone, message(Priority.NORMAL))).as("HTTP %s %s", c[0], c[1]).isEqualTo(c[2]);
        }
    }

    /** 401: the cached access token is dropped (the next push gets a new one) and one ERROR line names the setting, not the answer. */
    @Test
    void unauthorizedDropsTheTokenAndLogsOneLineWithoutTheAnswer(CapturedOutput output) throws Exception {
        FcmPushSender s = sender();
        fake.answer(SEND, Answer.of(401, "{\"error\":{\"code\":401,\"message\":\"Request had invalid authentication credentials secret-detail\",\"status\":\"UNAUTHENTICATED\"}}"),
                Answer.of(200, "{}"));
        assertThat(s.send(phone, message(Priority.NORMAL))).isEqualTo(SendResult.permanent(DeliveryReason.PROVIDER_ERROR));
        assertThat(s.send(phone, message(Priority.NORMAL))).isEqualTo(SendResult.accepted());
        assertThat(fake.requests(TOKEN_PATH)).hasSize(2);
        assertThat(output.getAll()).contains("FCM refused the server's credentials (HTTP 401").doesNotContain("secret-detail");
    }

    /** AC-8.6 + R-1: no answer within the read limit after the request went out → permanent TIMEOUT (FCM may have it; never twice). */
    @Test
    void noAnswerInTimeIsPermanentBecauseItMayHaveBeenSent() throws Exception {
        fake.answer(SEND, Answer.of(200, "{}").slow(2_000));
        FcmPushSender s = sender(Duration.ofMillis(300));
        long start = System.nanoTime();
        SendResult r = s.send(phone, message(Priority.NORMAL));
        assertThat(r).isEqualTo(SendResult.permanent(DeliveryReason.TIMEOUT));
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofMillis(1_500));
    }

    /** No connection: nothing was sent, so it is temporary (tried again after 1, 5, 30 minutes). Also for the token endpoint. */
    @Test
    void noConnectionIsTemporary() throws Exception {
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }
        PushProperties p = new PushProperties("providers", new PushProperties.Fcm(null, credentials(fake.url() + TOKEN_PATH).toString(),
                "http://127.0.0.1:" + closedPort), null, Duration.ofSeconds(2), Duration.ofSeconds(2), null, null);
        assertThat(new FcmPushSender(p, json, clock).send(phone, message(Priority.NORMAL))).isEqualTo(SendResult.temporary(DeliveryReason.NO_CONNECTION));

        PushProperties noTokenEndpoint = new PushProperties("providers", new PushProperties.Fcm(null,
                credentials("http://127.0.0.1:" + closedPort + TOKEN_PATH).toString(), fake.url()), null, Duration.ofSeconds(2), Duration.ofSeconds(2), null, null);
        SendResult r = new FcmPushSender(noTokenEndpoint, json, clock).send(phone, message(Priority.NORMAL));
        assertThat(r.outcome()).isEqualTo(Outcome.TEMPORARY_FAILURE);
        assertThat(fake.requests(SEND)).as("no push without a token").isEmpty();
    }

    /** The token endpoint refuses the credentials: permanent, one ERROR line; busy: temporary. */
    @Test
    void tokenEndpointAnswers(CapturedOutput output) throws Exception {
        FakeHttpServer.Answer refused = Answer.of(400, "{\"error\":\"invalid_grant\",\"error_description\":\"secret-grant-detail\"}");
        fake.close();
        fake = new FakeHttpServer();
        fake.answer(TOKEN_PATH, Answer.of(503, "{}"), refused);
        FcmPushSender s = sender();
        assertThat(s.send(phone, message(Priority.NORMAL))).isEqualTo(SendResult.temporary(DeliveryReason.PROVIDER_BUSY));
        assertThat(s.send(phone, message(Priority.NORMAL))).isEqualTo(SendResult.permanent(DeliveryReason.PROVIDER_ERROR));
        assertThat(fake.requests(SEND)).isEmpty();
        assertThat(output.getAll()).contains("FCM: the access token was refused (HTTP 400)").doesNotContain("secret-grant-detail");
    }

    /** AC-19.1/19.2: no file → FCM off; a bad file → off with one line that does not show the content. */
    @Test
    void missingOrBadCredentialsMeanOff(CapturedOutput output) throws Exception {
        PushProperties none = new PushProperties("providers", new PushProperties.Fcm(null, "  ", null), null, null, null, null, null);
        FcmPushSender off = new FcmPushSender(none, json, clock);
        assertThat(off.isSetUp()).isFalse();
        assertThat(off.send(phone, message(Priority.NORMAL))).isEqualTo(SendResult.permanent(DeliveryReason.NOT_SET_UP));

        Path bad = dir.resolve("bad.json");
        Files.writeString(bad, "{\"private_key\":\"-----BEGIN PRIVATE KEY-----\\nnot-a-key-secret\\n-----END PRIVATE KEY-----\","
                + "\"client_email\":\"x@y\",\"project_id\":\"p\"}");
        FcmPushSender broken = new FcmPushSender(new PushProperties("providers", new PushProperties.Fcm(null, bad.toString(), null), null, null, null, null, null),
                json, clock);
        assertThat(broken.isSetUp()).isFalse();
        FcmPushSender missingFile = new FcmPushSender(new PushProperties("providers",
                new PushProperties.Fcm(null, dir.resolve("absent.json").toString(), null), null, null, null, null, null), json, clock);
        assertThat(missingFile.isSetUp()).isFalse();
        assertThat(output.getAll()).contains("FCM is off").doesNotContain("not-a-key-secret");
    }

    /** C-8, trap 9, AC-18.3: whatever happens, the log never has the phone token, the texts, the access token or an answer body. */
    @Test
    void theLogNeverHasTokenTextOrAnswer(CapturedOutput output) throws Exception {
        FcmPushSender s = sender(Duration.ofMillis(300));
        fake.answer(SEND, Answer.of(200, "{\"name\":\"answer-body-secret\"}"), Answer.of(404, "{\"error\":{\"message\":\"answer-body-secret\"}}"),
                Answer.of(500, "answer-body-secret"), Answer.of(401, "answer-body-secret"), Answer.of(200, "{}").slow(1_000));
        for (int i = 0; i < 6; i++) {
            s.send(phone, message(Priority.NORMAL));
        }
        assertThat(output.getAll()).doesNotContain(PHONE_TOKEN).doesNotContain(ACCESS).doesNotContain("answer-body-secret")
                .doesNotContain("Payment recorded").doesNotContain("was recorded");
        assertThat(phone.toString()).doesNotContain(PHONE_TOKEN);
        assertThat(message(Priority.NORMAL).toString()).doesNotContain("Payment");
    }
}
