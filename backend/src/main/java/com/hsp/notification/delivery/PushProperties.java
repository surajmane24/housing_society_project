package com.hsp.notification.delivery;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code hsp.notification.push.*} (design 5.7, 8.4). All provider settings come from the environment (AC-19.1, C-9); a provider whose
 * settings are missing is off and its phones get {@code NOT_SET_UP} (AC-19.2). Blank values count as missing.
 *
 * @param mode {@code recording} (the in-memory stand-in of local, dev and CI; refused in strict profiles), {@code providers} (FCM and
 *     APNs), anything else: no push sender (the test profile uses its scripted test sender)
 * @param connectTimeout limit to open the connection to a provider (5 s)
 * @param readTimeout limit for the provider's answer once the request is sent (10 s, AC-8.6)
 * @param quietHoursEnabled quiet hours 22:00 to 07:00 (AC-10.1); only tests that do not test them switch them off (refused in strict
 *     profiles)
 * @param maxPerHour Normal pushes per person per hour (BR-13, AC-10.4: 10)
 */
@ConfigurationProperties("hsp.notification.push")
public record PushProperties(String mode, Fcm fcm, Apns apns, Duration connectTimeout, Duration readTimeout, Boolean quietHoursEnabled,
        Integer maxPerHour) {

    public static final String RECORDING = "recording";
    public static final String PROVIDERS = "providers";

    public PushProperties {
        mode = mode == null || mode.isBlank() ? PROVIDERS : mode.trim();
        fcm = fcm == null ? new Fcm(null, null, null) : fcm;
        apns = apns == null ? new Apns(null, null, null, null, null, false) : apns;
        connectTimeout = connectTimeout == null ? Duration.ofSeconds(5) : connectTimeout;
        readTimeout = readTimeout == null ? Duration.ofSeconds(10) : readTimeout;
        quietHoursEnabled = quietHoursEnabled == null || quietHoursEnabled;
        maxPerHour = maxPerHour == null ? 10 : maxPerHour;
    }

    /**
     * FCM HTTP v1 (Android).
     *
     * @param projectId the Firebase project ({@code HSP_FCM_PROJECT_ID}; else {@code project_id} of the credentials file)
     * @param credentialsFile the service-account JSON file ({@code HSP_FCM_CREDENTIALS_FILE}); never in git
     * @param baseUrl the FCM address (tests point it to a local fake server)
     */
    public record Fcm(String projectId, String credentialsFile, String baseUrl) {

        public Fcm {
            baseUrl = baseUrl == null || baseUrl.isBlank() ? "https://fcm.googleapis.com" : baseUrl;
        }
    }

    /**
     * APNs with token authentication (iOS).
     *
     * @param keyFile the {@code .p8} key ({@code HSP_APNS_KEY_FILE}); never in git
     * @param keyId its key id ({@code HSP_APNS_KEY_ID})
     * @param teamId the Apple team ({@code HSP_APNS_TEAM_ID})
     * @param topic the app's bundle id ({@code HSP_APNS_TOPIC})
     * @param baseUrl override of the APNs address (tests); else production or sandbox by {@code production}
     * @param production the production host instead of the sandbox ({@code HSP_APNS_PRODUCTION})
     */
    public record Apns(String keyFile, String keyId, String teamId, String topic, String baseUrl, boolean production) {}

    static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
