package com.hsp.notification.delivery;

import com.hsp.notification.api.ChannelSender.SendResult;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.api.Priority;
import com.hsp.notification.device.DeviceRegistration;
import com.hsp.notification.device.DeviceRegistration.Provider;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.ECPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * iOS push straight through APNs (design 5.7, D-6, T-C3): {@code POST {host}/3/device/{token}} over HTTP/2 with the JDK
 * {@link HttpClient}, token authentication by an ES256 JWT signed with nimbus-jose-jwt from the {@code .p8} key
 * ({@code HSP_APNS_KEY_FILE}, {@code HSP_APNS_KEY_ID}, {@code HSP_APNS_TEAM_ID}); topic {@code HSP_APNS_TOPIC}; production or sandbox
 * host by {@code HSP_APNS_PRODUCTION}. The JWT is made again after 40 minutes (Apple: not more often than every 20 minutes, valid for
 * one hour). Answers (see {@link PushSender} for temporary versus permanent):
 * <ul>
 *   <li>200 → accepted;</li>
 *   <li>410, 400 {@code BadDeviceToken} or {@code DeviceTokenNotForTopic} → permanent {@code DEVICE_NOT_REGISTERED} (AC-7.5);</li>
 *   <li>403 → permanent {@code PROVIDER_ERROR} and one ERROR line (key); an expired or invalid provider token is made again next time;
 *       other 4xx → permanent {@code PROVIDER_ERROR};</li>
 *   <li>429, 5xx → temporary {@code PROVIDER_BUSY}; no connection → temporary {@code NO_CONNECTION}; no answer in time after the
 *       request went out → permanent {@code TIMEOUT} ({@link PushHttp}, R-1).</li>
 * </ul>
 * Never logs the token, the texts, the JWT or the answer body (design 7.4).
 */
public class ApnsPushSender implements PushSender {

    static final String PRODUCTION_URL = "https://api.push.apple.com";
    static final String SANDBOX_URL = "https://api.sandbox.push.apple.com";
    static final Duration JWT_REFRESH = Duration.ofMinutes(40);
    private static final Set<String> GONE = Set.of("BadDeviceToken", "DeviceTokenNotForTopic", "Unregistered");
    private static final Set<String> STALE_JWT = Set.of("ExpiredProviderToken", "InvalidProviderToken");

    private static final Logger log = LoggerFactory.getLogger(ApnsPushSender.class);

    /** The key and its ids; {@code toString} without the key. */
    record Key(String keyId, String teamId, String topic, ECPrivateKey privateKey) {

        @Override
        public String toString() {
            return "Key[" + keyId + "]";
        }
    }

    private record Jwt(String value, Instant madeAt) {}

    private final Key key;
    private final String baseUrl;
    private final JsonMapper json;
    private final Clock clock;
    private final HttpClient http;
    private final Duration readTimeout;
    private Jwt jwt;

    public ApnsPushSender(PushProperties properties, JsonMapper json, Clock clock) {
        this.json = json;
        this.clock = clock;
        this.readTimeout = properties.readTimeout();
        this.http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_2).connectTimeout(properties.connectTimeout())
                .followRedirects(HttpClient.Redirect.NEVER).build();
        PushProperties.Apns apns = properties.apns();
        this.key = load(apns);
        String base = PushProperties.isBlank(apns.baseUrl()) ? (apns.production() ? PRODUCTION_URL : SANDBOX_URL) : apns.baseUrl().trim();
        this.baseUrl = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    }

    /** Reads the {@code .p8} key; null (APNs off, AC-19.2) when it is not configured or not usable. Never logs its content. */
    static Key load(PushProperties.Apns apns) {
        if (PushProperties.isBlank(apns.keyFile()) && PushProperties.isBlank(apns.keyId()) && PushProperties.isBlank(apns.teamId())
                && PushProperties.isBlank(apns.topic())) {
            return null;
        }
        if (PushProperties.isBlank(apns.keyFile()) || PushProperties.isBlank(apns.keyId()) || PushProperties.isBlank(apns.teamId())
                || PushProperties.isBlank(apns.topic())) {
            log.error("APNs is off: set all of HSP_APNS_KEY_FILE, HSP_APNS_KEY_ID, HSP_APNS_TEAM_ID and HSP_APNS_TOPIC");
            return null;
        }
        try {
            String pem = Files.readString(Path.of(apns.keyFile()), StandardCharsets.US_ASCII);
            return new Key(apns.keyId().trim(), apns.teamId().trim(), apns.topic().trim(), ecKey(pem));
        } catch (IOException | RuntimeException | GeneralSecurityException e) {
            log.error("APNs is off: the key file cannot be read ({})", e.getClass().getSimpleName());
            return null;
        }
    }

    static ECPrivateKey ecKey(String pem) throws GeneralSecurityException {
        String base64 = pem.replace("-----BEGIN PRIVATE KEY-----", "").replace("-----END PRIVATE KEY-----", "").replaceAll("\\s", "");
        return (ECPrivateKey) KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(base64)));
    }

    /** The APNs address in use (production, sandbox or a test override). */
    String baseUrl() {
        return baseUrl;
    }

    @Override
    public boolean handles(Provider provider) {
        return provider == Provider.APNS;
    }

    @Override
    public boolean isSetUp() {
        return key != null;
    }

    @Override
    public String label() {
        return "APNs";
    }

    @Override
    public SendResult send(DeviceRegistration phone, PushMessage message) {
        if (key == null) {
            return SendResult.permanent(DeliveryReason.NOT_SET_UP);
        }
        String bearer;
        try {
            bearer = providerToken();
        } catch (JOSEException e) {
            log.error("APNs: the provider token cannot be signed ({})", e.getClass().getSimpleName());
            return SendResult.permanent(DeliveryReason.PROVIDER_ERROR);
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/3/device/" + URLEncoder.encode(phone.pushToken(), StandardCharsets.UTF_8)))
                .timeout(readTimeout).header("authorization", "bearer " + bearer).header("apns-topic", key.topic())
                .header("apns-push-type", "alert").header("apns-priority", message.priority() == Priority.URGENT ? "10" : "5")
                .header("content-type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload(message), StandardCharsets.UTF_8)).build();
        return PushHttp.call(http, request, this::answer);
    }

    /** AC-7.8: the alert title and body and the Inbox item id only. */
    String payload(PushMessage message) {
        Map<String, Object> alert = new LinkedHashMap<>();
        alert.put("title", message.title() == null ? "" : message.title());
        alert.put("body", message.body() == null ? "" : message.body());
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("aps", Map.of("alert", alert, "sound", "default"));
        if (message.inboxItemId() != null) {
            root.put("inboxItemId", message.inboxItemId().toString());
        }
        return json.writeValueAsString(root);
    }

    SendResult answer(int status, String body) {
        if (status == 200) {
            return SendResult.accepted();
        }
        String reason = reason(body);
        if (status == 410 || (status == 400 && reason != null && GONE.contains(reason))) {
            return SendResult.permanent(DeliveryReason.DEVICE_NOT_REGISTERED);
        }
        if (status == 403) {
            if (reason != null && STALE_JWT.contains(reason)) {
                forgetJwt();
            }
            log.error("APNs refused the server's key (HTTP 403, {}): check HSP_APNS_KEY_FILE, HSP_APNS_KEY_ID and HSP_APNS_TEAM_ID",
                    reason == null ? "-" : reason);
            return SendResult.permanent(DeliveryReason.PROVIDER_ERROR);
        }
        if (status == 429 || status >= 500) {
            return SendResult.temporary(DeliveryReason.PROVIDER_BUSY);
        }
        return SendResult.permanent(DeliveryReason.PROVIDER_ERROR);
    }

    /** {@code reason} of the APNs answer; a code only, logged at most as the code. */
    private String reason(String body) {
        if (body == null || body.isBlank()) {
            return null;
        }
        try {
            JsonNode root = json.readTree(body);
            JsonNode r = root == null ? null : root.get("reason");
            return r != null && r.isString() && r.asString().matches("[A-Za-z]{1,64}") ? r.asString() : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The cached provider token, made again after {@link #JWT_REFRESH}. */
    synchronized String providerToken() throws JOSEException {
        Instant now = clock.instant();
        if (jwt != null && now.isBefore(jwt.madeAt().plus(JWT_REFRESH)) && !now.isBefore(jwt.madeAt())) {
            return jwt.value();
        }
        SignedJWT signed = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.ES256).keyID(key.keyId()).build(),
                new JWTClaimsSet.Builder().issuer(key.teamId()).issueTime(Date.from(now)).build());
        signed.sign(new ECDSASigner(key.privateKey()));
        jwt = new Jwt(signed.serialize(), now);
        return jwt.value();
    }

    private synchronized void forgetJwt() {
        jwt = null;
    }
}
