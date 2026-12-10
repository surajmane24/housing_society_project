package com.hsp.common.config;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Environment;

/**
 * Safe start (ADR-007, SEC-2, AC-8.2): the server refuses to start with a missing or weak setting.
 *
 * <p>"Strict" means that none of the profiles {@code local}, {@code test}, {@code dev} is active. So "no profile at
 * all" is strict as well. {@code local} or {@code test} together with {@code staging} or {@code prod} is refused.
 * All problems are reported in one message, without the values (a secret never reaches the log).
 *
 * <p>The checks are a pure function of the environment ({@link #problems}), so every refusal is unit-tested. It is
 * registered in {@code META-INF/spring.factories} and runs after the configuration files are read.
 */
public class StartupSettingsGuard implements EnvironmentPostProcessor, Ordered {

    /** Values that start with this marker are the published local-development values and never pass outside local/test. */
    public static final String LOCAL_MARKER = "local-only-";
    static final Set<String> RELAXED = Set.of("local", "test", "dev");
    static final Set<String> SERVER = Set.of("staging", "prod");
    static final int MIN_SECRET_BYTES = 32;
    static final Duration MAX_ACCESS_TTL = Duration.ofMinutes(15);

    private static final String AUTH = "hsp.auth.";
    private static final List<String> DURATIONS = List.of("code-ttl", "resend-after", "access-ttl", "reuse-window",
            "idle-web", "idle-mobile", "session-max", "invite-ttl");
    private static final List<String> COUNTS = List.of("code-max-tries", "codes-per-number-hour",
            "codes-per-number-day", "codes-per-address-hour");

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        List<String> problems = problems(environment);
        if (!problems.isEmpty()) {
            throw new IllegalStateException("The server does not start because of its settings:\n - "
                    + String.join("\n - ", problems));
        }
    }

    /** True when none of the profiles local, test, dev is active ("no profile" counts as strict). */
    public static boolean isStrict(Environment env) {
        return java.util.Arrays.stream(env.getActiveProfiles()).noneMatch(RELAXED::contains);
    }

    /** Every problem of the settings, as short texts without any secret value. Empty = the start may go on. */
    public static List<String> problems(Environment env) {
        List<String> out = new ArrayList<>();
        Set<String> active = Set.of(env.getActiveProfiles());
        boolean relaxedProfile = active.stream().anyMatch(RELAXED::contains);
        boolean strict = !relaxedProfile;
        boolean server = active.stream().anyMatch(SERVER::contains);
        if (relaxedProfile && server) {
            out.add("profiles: local, test or dev cannot be combined with staging or prod");
        }
        boolean secretsRequired = strict || active.contains("dev");

        // time and count limits
        for (String key : DURATIONS) {
            Duration d = duration(env, AUTH + key, out);
            if (d != null && (d.isNegative() || d.isZero())) {
                out.add(AUTH + key + " must be positive");
            }
        }
        for (String key : COUNTS) {
            String raw = read(env, AUTH + key, out);
            if (raw != null && !raw.isBlank()) {
                try {
                    if (Integer.parseInt(raw.trim()) <= 0) {
                        out.add(AUTH + key + " must be positive");
                    }
                } catch (NumberFormatException e) {
                    out.add(AUTH + key + " must be a whole number");
                }
            }
        }
        Duration access = duration(env, AUTH + "access-ttl", new ArrayList<>());
        if (access != null && access.compareTo(MAX_ACCESS_TTL) > 0) {
            out.add(AUTH + "access-ttl must be at most 15 minutes");
        }

        // secrets
        String jwt = read(env, AUTH + "jwt-secret", out);
        String hash = read(env, AUTH + "hash-key", out);
        if (secretsRequired) {
            checkSecret(AUTH + "jwt-secret (HSP_JWT_SECRET)", jwt, out);
            checkSecret(AUTH + "hash-key (HSP_AUTH_HASH_KEY)", hash, out);
            if (jwt != null && !jwt.isBlank() && jwt.equals(hash)) {
                out.add("hsp.auth.jwt-secret and hsp.auth.hash-key must be different");
            }
        }

        // cookie, code delivery, web address
        String cookieSecure = read(env, AUTH + "cookie-secure", out);
        String delivery = read(env, AUTH + "code-delivery", out);
        String webUrl = read(env, "hsp.web-app-url", out);
        if (strict) {
            if (!"true".equalsIgnoreCase(blankToNull(cookieSecure))) {
                out.add("hsp.auth.cookie-secure must be true");
            }
            if (delivery == null || delivery.isBlank()) {
                out.add("hsp.auth.code-delivery (HSP_CODE_DELIVERY) is required");
            } else if ("mail-catcher".equalsIgnoreCase(delivery.trim())) {
                out.add("hsp.auth.code-delivery: mail-catcher is not allowed here");
            }
            if (webUrl == null || webUrl.isBlank()) {
                out.add("hsp.web-app-url (HSP_WEB_APP_URL) is required");
            } else if (!webUrl.trim().startsWith("https://")) {
                out.add("hsp.web-app-url must start with https://");
            }
        }

        // CORS (SEC-6)
        String cors = read(env, "hsp.cors.allowed-origins", out);
        if (cors != null && cors.contains("${")) {
            out.add("hsp.cors.allowed-origins contains an unresolved ${...}");
        }
        if (cors != null && cors.contains("*")) {
            out.add("hsp.cors.allowed-origins must not contain *");
        }
        if (strict) {
            if (cors == null || cors.isBlank()) {
                out.add("hsp.cors.allowed-origins (HSP_CORS_ALLOWED_ORIGINS) must not be empty");
            } else {
                for (String origin : cors.split(",")) {
                    if (!origin.trim().startsWith("https://")) {
                        out.add("hsp.cors.allowed-origins: every origin must start with https://");
                        break;
                    }
                }
            }
        }
        return out;
    }

    private static void checkSecret(String label, String value, List<String> out) {
        String name = label.substring(0, label.indexOf(' '));
        if (value == null || value.isBlank()) {
            out.add(label + " is required");
        } else if (value.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            out.add(name + " must be at least 32 bytes long");
        } else if (value.startsWith(LOCAL_MARKER)) {
            out.add(name + " has the published local value");
        }
    }

    private static String read(Environment env, String key, List<String> out) {
        try {
            return env.getProperty(key);
        } catch (IllegalArgumentException e) {
            out.add(key + " has a placeholder that cannot be resolved");
            return null;
        }
    }

    private static Duration duration(Environment env, String key, List<String> out) {
        String raw = read(env, key, out);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return DurationStyle.detectAndParse(raw.trim());
        } catch (IllegalArgumentException e) {
            out.add(key + " is not a valid duration");
            return null;
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
