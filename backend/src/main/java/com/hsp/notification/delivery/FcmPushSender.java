package com.hsp.notification.delivery;

import com.hsp.notification.api.ChannelSender.SendResult;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.api.Priority;
import com.hsp.notification.device.DeviceRegistration;
import com.hsp.notification.device.DeviceRegistration.Provider;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.channels.UnresolvedAddressException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Android push through FCM HTTP v1 (design 5.7, D-6): {@code POST {base}/v1/projects/{project}/messages:send} with an OAuth2 access
 * token of the service account ({@code HSP_FCM_CREDENTIALS_FILE}), got by an RS256 JWT signed with nimbus-jose-jwt (no Google
 * library) and kept until 5 minutes before it runs out. Limits: {@code connectTimeout} to connect, {@code readTimeout} for the answer
 * (AC-8.6). Answers (see {@link PushSender} for temporary versus permanent):
 * <ul>
 *   <li>200 → accepted;</li>
 *   <li>404 or {@code UNREGISTERED}, 400 {@code INVALID_ARGUMENT} about the registration token → permanent {@code DEVICE_NOT_REGISTERED}
 *       (the registration is deleted, AC-7.5);</li>
 *   <li>401, 403 → permanent {@code PROVIDER_ERROR} and one ERROR line (credentials); other 4xx → permanent {@code PROVIDER_ERROR};</li>
 *   <li>429, 5xx → temporary {@code PROVIDER_BUSY}; no connection (refused, connect time-out, unknown host) → temporary
 *       {@code NO_CONNECTION};</li>
 *   <li>no answer in time after the request went out, or the connection broke then → permanent {@code TIMEOUT} / {@code PROVIDER_ERROR}:
 *       FCM may have taken it, and it has no idempotency key, so it is not sent again (R-1, slice A test report observation 3).</li>
 * </ul>
 * Never logs the token, the texts, the access token or the answer body (design 7.4).
 */
public class FcmPushSender implements PushSender {

    static final String SCOPE = "https://www.googleapis.com/auth/firebase.messaging";
    static final String DEFAULT_TOKEN_URI = "https://oauth2.googleapis.com/token";
    private static final Duration TOKEN_LIFETIME = Duration.ofHours(1);
    private static final Duration TOKEN_MARGIN = Duration.ofMinutes(5);

    private static final Logger log = LoggerFactory.getLogger(FcmPushSender.class);

    /** The parts of the service-account file that are needed; {@code toString} without the key. */
    record Credentials(String projectId, String clientEmail, String privateKeyId, RSAPrivateKey privateKey, String tokenUri) {

        @Override
        public String toString() {
            return "Credentials[" + projectId + "]";
        }
    }

    private record AccessToken(String value, Instant expiresAt) {}

    /** A token could not be got; the push did not go out. */
    private static final class NoAccessToken extends Exception {
        private final transient SendResult result;

        NoAccessToken(SendResult result) {
            super(null, null, false, false);
            this.result = result;
        }
    }

    private final Credentials credentials;
    private final String sendUrl;
    private final JsonMapper json;
    private final Clock clock;
    private final HttpClient http;
    private final Duration readTimeout;
    private AccessToken token;

    public FcmPushSender(PushProperties properties, JsonMapper json, Clock clock) {
        this.json = json;
        this.clock = clock;
        this.readTimeout = properties.readTimeout();
        this.http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(properties.connectTimeout())
                .followRedirects(HttpClient.Redirect.NEVER).build();
        this.credentials = load(properties.fcm(), json);
        this.sendUrl = credentials == null ? null
                : stripSlash(properties.fcm().baseUrl()) + "/v1/projects/" + URLEncoder.encode(credentials.projectId(), StandardCharsets.UTF_8)
                        + "/messages:send";
    }

    /** Reads the service-account file; null (FCM off, AC-19.2) when it is not configured or not usable. Never logs its content. */
    static Credentials load(PushProperties.Fcm fcm, JsonMapper json) {
        if (PushProperties.isBlank(fcm.credentialsFile())) {
            return null;
        }
        try {
            JsonNode file = json.readTree(Files.readString(Path.of(fcm.credentialsFile()), StandardCharsets.UTF_8));
            String project = PushProperties.isBlank(fcm.projectId()) ? text(file, "project_id") : fcm.projectId().trim();
            String email = text(file, "client_email");
            String pem = text(file, "private_key");
            if (PushProperties.isBlank(project) || PushProperties.isBlank(email) || PushProperties.isBlank(pem)) {
                log.error("FCM is off: the credentials file lacks project_id, client_email or private_key");
                return null;
            }
            String tokenUri = PushProperties.isBlank(text(file, "token_uri")) ? DEFAULT_TOKEN_URI : text(file, "token_uri");
            return new Credentials(project, email, text(file, "private_key_id"), rsaKey(pem), tokenUri);
        } catch (IOException | RuntimeException | GeneralSecurityException e) {
            log.error("FCM is off: the credentials file cannot be read ({})", e.getClass().getSimpleName());
            return null;
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode v = node.get(field);
        return v == null || v.isNull() ? null : v.asString();
    }

    static RSAPrivateKey rsaKey(String pem) throws GeneralSecurityException {
        String base64 = pem.replace("-----BEGIN PRIVATE KEY-----", "").replace("-----END PRIVATE KEY-----", "").replaceAll("\\s", "");
        return (RSAPrivateKey) KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(base64)));
    }

    private static String stripSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    @Override
    public boolean handles(Provider provider) {
        return provider == Provider.FCM;
    }

    @Override
    public boolean isSetUp() {
        return credentials != null;
    }

    @Override
    public String label() {
        return "FCM";
    }

    @Override
    public SendResult send(DeviceRegistration phone, PushMessage message) {
        if (credentials == null) {
            return SendResult.permanent(DeliveryReason.NOT_SET_UP);
        }
        String access;
        try {
            access = accessToken();
        } catch (NoAccessToken e) {
            return e.result;
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create(sendUrl)).timeout(readTimeout)
                .header("Authorization", "Bearer " + access).header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(payload(phone.pushToken(), message), StandardCharsets.UTF_8)).build();
        HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (HttpConnectTimeoutException | ConnectException | UnresolvedAddressException e) {
            return SendResult.temporary(DeliveryReason.NO_CONNECTION);
        } catch (HttpTimeoutException e) {
            return SendResult.permanent(DeliveryReason.TIMEOUT);
        } catch (IOException e) {
            return connectFailure(e) ? SendResult.temporary(DeliveryReason.NO_CONNECTION) : SendResult.permanent(DeliveryReason.PROVIDER_ERROR);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return SendResult.permanent(DeliveryReason.TIMEOUT);
        }
        return answer(response.statusCode(), response.body());
    }

    /** AC-7.8: only the token, the title, the body and the Inbox item id; Android priority HIGH for Urgent, NORMAL otherwise. */
    String payload(String pushToken, PushMessage message) {
        Map<String, Object> data = new LinkedHashMap<>();
        if (message.inboxItemId() != null) {
            data.put("inboxItemId", message.inboxItemId().toString());
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("token", pushToken);
        m.put("notification", Map.of("title", message.title() == null ? "" : message.title(), "body",
                message.body() == null ? "" : message.body()));
        m.put("data", data);
        m.put("android", Map.of("priority", message.priority() == Priority.URGENT ? "HIGH" : "NORMAL"));
        return json.writeValueAsString(Map.of("message", m));
    }

    SendResult answer(int status, String body) {
        if (status >= 200 && status < 300) {
            return SendResult.accepted();
        }
        String errorCode = errorCode(body);
        String message = errorMessage(body);
        if (status == 404 || "UNREGISTERED".equals(errorCode)
                || (status == 400 && "INVALID_ARGUMENT".equals(errorCode) && message.contains("registration token"))) {
            return SendResult.permanent(DeliveryReason.DEVICE_NOT_REGISTERED);
        }
        if (status == 401 || status == 403) {
            if (status == 401) {
                forgetToken();
            }
            log.error("FCM refused the server's credentials (HTTP {}, {}): check HSP_FCM_CREDENTIALS_FILE and HSP_FCM_PROJECT_ID", status,
                    errorCode == null ? "-" : errorCode);
            return SendResult.permanent(DeliveryReason.PROVIDER_ERROR);
        }
        if (status == 429 || status >= 500) {
            return SendResult.temporary(DeliveryReason.PROVIDER_BUSY);
        }
        return SendResult.permanent(DeliveryReason.PROVIDER_ERROR);
    }

    /** {@code error.details[].errorCode} (FcmError), else {@code error.status}; codes only, never logged as text. */
    private String errorCode(String body) {
        JsonNode error = error(body);
        if (error == null) {
            return null;
        }
        JsonNode details = error.get("details");
        if (details != null && details.isArray()) {
            for (JsonNode d : details) {
                JsonNode code = d.get("errorCode");
                if (code != null && code.isString()) {
                    return code.asString();
                }
            }
        }
        JsonNode status = error.get("status");
        return status != null && status.isString() ? status.asString() : null;
    }

    private String errorMessage(String body) {
        JsonNode error = error(body);
        JsonNode m = error == null ? null : error.get("message");
        return m != null && m.isString() ? m.asString().toLowerCase(Locale.ROOT) : "";
    }

    private JsonNode error(String body) {
        if (body == null || body.isBlank()) {
            return null;
        }
        try {
            JsonNode root = json.readTree(body);
            JsonNode e = root == null ? null : root.get("error");
            return e != null && e.isObject() ? e : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The cached access token, or a new one when it runs out within 5 minutes. One request at a time. */
    synchronized String accessToken() throws NoAccessToken {
        Instant now = clock.instant();
        if (token != null && now.isBefore(token.expiresAt().minus(TOKEN_MARGIN))) {
            return token.value();
        }
        String assertion;
        try {
            assertion = assertion(now);
        } catch (JOSEException e) {
            log.error("FCM: the access token request cannot be signed ({})", e.getClass().getSimpleName());
            throw new NoAccessToken(SendResult.permanent(DeliveryReason.PROVIDER_ERROR));
        }
        String form = "grant_type=" + URLEncoder.encode("urn:ietf:params:oauth:grant-type:jwt-bearer", StandardCharsets.UTF_8) + "&assertion="
                + URLEncoder.encode(assertion, StandardCharsets.UTF_8);
        HttpRequest request = HttpRequest.newBuilder(URI.create(credentials.tokenUri())).timeout(readTimeout)
                .header("Content-Type", "application/x-www-form-urlencoded").POST(HttpRequest.BodyPublishers.ofString(form)).build();
        HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            // no push went out: trying again later is safe
            throw new NoAccessToken(SendResult.temporary(e instanceof HttpTimeoutException && !(e instanceof HttpConnectTimeoutException)
                    ? DeliveryReason.TIMEOUT : DeliveryReason.NO_CONNECTION));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new NoAccessToken(SendResult.temporary(DeliveryReason.TIMEOUT));
        }
        if (response.statusCode() == 429 || response.statusCode() >= 500) {
            throw new NoAccessToken(SendResult.temporary(DeliveryReason.PROVIDER_BUSY));
        }
        if (response.statusCode() != 200) {
            log.error("FCM: the access token was refused (HTTP {}): check HSP_FCM_CREDENTIALS_FILE", response.statusCode());
            throw new NoAccessToken(SendResult.permanent(DeliveryReason.PROVIDER_ERROR));
        }
        try {
            JsonNode body = json.readTree(response.body());
            String value = text(body, "access_token");
            long seconds = body.has("expires_in") ? body.get("expires_in").asLong() : TOKEN_LIFETIME.toSeconds();
            if (PushProperties.isBlank(value)) {
                throw new IllegalStateException("no access_token");
            }
            token = new AccessToken(value, now.plusSeconds(seconds));
            return value;
        } catch (RuntimeException e) {
            log.error("FCM: the access token answer cannot be read ({})", e.getClass().getSimpleName());
            throw new NoAccessToken(SendResult.permanent(DeliveryReason.PROVIDER_ERROR));
        }
    }

    private synchronized void forgetToken() {
        token = null;
    }

    /** RS256 JWT of the service account (Google's documented claims: iss, scope, aud = token URI, iat, exp = iat + 1 h). */
    String assertion(Instant now) throws JOSEException {
        JWSHeader.Builder header = new JWSHeader.Builder(JWSAlgorithm.RS256).type(JOSEObjectType.JWT);
        if (!PushProperties.isBlank(credentials.privateKeyId())) {
            header.keyID(credentials.privateKeyId());
        }
        JWTClaimsSet claims = new JWTClaimsSet.Builder().issuer(credentials.clientEmail()).audience(credentials.tokenUri())
                .claim("scope", SCOPE).issueTime(Date.from(now)).expirationTime(Date.from(now.plus(TOKEN_LIFETIME))).build();
        SignedJWT jwt = new SignedJWT(header.build(), claims);
        jwt.sign(new RSASSASigner(credentials.privateKey()));
        return jwt.serialize();
    }

    /** A failure before anything was sent (the connection could not be opened). */
    static boolean connectFailure(IOException e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof ConnectException || t instanceof HttpConnectTimeoutException || t instanceof UnresolvedAddressException) {
                return true;
            }
        }
        return false;
    }
}
