package com.hsp.common.config;

import com.hsp.common.security.DataKeys;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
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
    /** The invented secrets of {@code infra/server/.env.smoke}; its test runs in the profile {@code dev}, which takes them. */
    static final String SMOKE_MARKER = "smoke-only-";
    static final Set<String> RELAXED = Set.of("local", "test", "dev");
    static final Set<String> SERVER = Set.of("staging", "prod");
    static final int MIN_SECRET_BYTES = 32;
    static final Duration MAX_ACCESS_TTL = Duration.ofMinutes(15);

    private static final String AUTH = "hsp.auth.";
    private static final List<String> DURATIONS = List.of("code-ttl", "device-ttl", "resend-after", "access-ttl", "reuse-window",
            "idle-web", "idle-mobile", "session-max", "invite-ttl");
    private static final List<String> COUNTS = List.of("code-max-tries", "codes-per-number-hour",
            "codes-per-number-day", "codes-per-address-hour", "codes-per-number-address-hour", "codes-per-number-address-day",
            "device-reserve-per-day", "wrong-codes-per-address-hour", "wrong-codes-per-address-day", "wrong-codes-warn-day", "reuse-max-uses");

    /** Upper limits in strict mode (SEC-18, design 5.7): a limit that is switched off by a huge value is refused. */
    private static final Map<String, Duration> MAX_DURATION = Map.of("code-ttl", Duration.ofMinutes(15), "device-ttl", Duration.ofDays(90),
            "reuse-window", Duration.ofMinutes(2), "idle-web", Duration.ofDays(30), "idle-mobile", Duration.ofDays(90),
            "session-max", Duration.ofDays(180), "invite-ttl", Duration.ofDays(90));
    private static final Duration MIN_RESEND_AFTER = Duration.ofSeconds(30);
    private static final Map<String, Integer> MAX_COUNT = Map.ofEntries(Map.entry("code-max-tries", 10), Map.entry("codes-per-number-hour", 10), Map.entry("codes-per-number-day", 20),
            Map.entry("codes-per-address-hour", 300), Map.entry("codes-per-number-address-hour", 10), Map.entry("codes-per-number-address-day", 19),
            Map.entry("device-reserve-per-day", 5), Map.entry("wrong-codes-per-address-hour", 100), Map.entry("wrong-codes-per-address-day", 300),
            Map.entry("wrong-codes-warn-day", 1000), Map.entry("reuse-max-uses", 20));
    private static final Set<String> HEALTH_ONLY = Set.of("/actuator/health", "/actuator/health/**");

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
        if (MIGRATE.equals(read(env, "hsp.command", out))) {
            checkDatabaseUsers(env, strict, secretsRequired, out); // the migration step opens no port and needs nothing but the database
            return out;
        }

        // time and count limits
        for (String key : DURATIONS) {
            if (strict && isBlank(env, AUTH + key)) {
                out.add(AUTH + key + " must not be blank");
            }
            Duration d = duration(env, AUTH + key, out);
            if (d != null && (d.isNegative() || d.isZero())) {
                out.add(AUTH + key + " must be positive");
            } else if (strict && d != null && MAX_DURATION.containsKey(key) && d.compareTo(MAX_DURATION.get(key)) > 0) {
                out.add(AUTH + key + " must be at most " + MAX_DURATION.get(key));
            } else if (strict && d != null && key.equals("resend-after") && d.compareTo(MIN_RESEND_AFTER) < 0) {
                out.add(AUTH + "resend-after must be at least 30 seconds");
            }
        }
        for (String key : COUNTS) {
            String raw = read(env, AUTH + key, out);
            if (strict && (raw == null || raw.isBlank())) {
                out.add(AUTH + key + " must not be blank");
            } else if (raw != null && !raw.isBlank()) {
                try {
                    int n = Integer.parseInt(raw.trim());
                    if (n <= 0) {
                        out.add(AUTH + key + " must be positive");
                    } else if (strict && n > MAX_COUNT.get(key)) {
                        out.add(AUTH + key + " must be at most " + MAX_COUNT.get(key));
                    }
                } catch (NumberFormatException e) {
                    out.add(AUTH + key + " must be a whole number");
                }
            }
        }
        // F-025 AC-12.2: one connection alone must not be able to use up the day of a number
        Integer day = wholeNumber(env, AUTH + "codes-per-number-day");
        Integer dayOfOneAddress = wholeNumber(env, AUTH + "codes-per-number-address-day");
        if (strict && day != null && dayOfOneAddress != null && dayOfOneAddress >= day) {
            out.add(AUTH + "codes-per-number-address-day must be less than " + AUTH + "codes-per-number-day");
        }
        Duration access = duration(env, AUTH + "access-ttl", new ArrayList<>());
        if (access != null && access.compareTo(MAX_ACCESS_TTL) > 0) {
            out.add(AUTH + "access-ttl must be at most 15 minutes");
        }

        // secrets
        String jwt = read(env, AUTH + "jwt-secret", out);
        String hash = read(env, AUTH + "hash-key", out);
        if (secretsRequired) {
            checkSecret(AUTH + "jwt-secret (HSP_JWT_SECRET)", jwt, strict, out);
            checkSecret(AUTH + "hash-key (HSP_AUTH_HASH_KEY)", hash, strict, out);
            if (!strict && jwt != null && !jwt.isBlank() && jwt.equals(hash)) {
                out.add("hsp.auth.jwt-secret and hsp.auth.hash-key must be different");
            }
        }

        checkDataKey(env, secretsRequired, out);
        if (strict) {
            checkEverySecretIsAnother(env, out);
        }

        // cookie, web address
        String cookieSecure = read(env, AUTH + "cookie-secure", out);
        String webUrl = read(env, "hsp.web-app-url", out);
        if (strict) {
            if (!"true".equalsIgnoreCase(blankToNull(cookieSecure))) {
                out.add("hsp.auth.cookie-secure must be true");
            }
            if (webUrl == null || webUrl.isBlank()) {
                out.add("hsp.web-app-url (HSP_WEB_APP_URL) is required");
            } else if (!webUrl.trim().startsWith("https://")) {
                out.add("hsp.web-app-url must start with https://");
            }
        }

        // public paths (SEC-18): a YAML list is not visible to getProperty, so it is read with the Binder
        if (strict) {
            List<String> publicPaths = Binder.get(env).bind("hsp.security.public-paths", Bindable.listOf(String.class)).orElse(List.of());
            for (String path : publicPaths) {
                if (!HEALTH_ONLY.contains(path.trim())) {
                    out.add("hsp.security.public-paths: only /actuator/health and /actuator/health/** may be public, not " + path.trim());
                }
            }
        }

        // forwarded addresses (SEC-14, design 14.6): the caller address is the direct connection unless a proxy is set up (B-004)
        String strategy = blankToNull(read(env, "server.forward-headers-strategy", out));
        if (strategy != null && strategy.equalsIgnoreCase("framework")) {
            out.add("server.forward-headers-strategy: framework is not allowed (the caller address could be invented)");
        }
        if ("native".equalsIgnoreCase(strategy)) {
            checkProxyAddress(env, out);
        } else {
            for (String key : List.of("server.tomcat.remoteip.remote-ip-header", "server.tomcat.remoteip.protocol-header")) {
                if (blankToNull(read(env, key, out)) != null) {
                    out.add(key + " is only allowed together with server.forward-headers-strategy: native");
                }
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
        checkFlatSettings(env, strict, out);
        String operator = blankToNull(read(env, "hsp.ops.operator-email", out));
        if (operator != null && com.hsp.common.contact.EmailAddress.parse(operator).isEmpty()) {
            out.add("hsp.ops.operator-email (HSP_OPERATOR_EMAIL) must be one valid e-mail address, or empty");
        }
        checkRange(env, "hsp.ops.clock-fail-runs", 1, 288, strict, out);
        checkRequestLimits(env, strict, out);
        checkStatements(env, strict, out);
        MAIL_LIMITS.forEach((key, usual) -> checkRange(env, "hsp.notification.email.limits." + key, 1, 100L * usual, strict, out));
        checkKeptLoginCodes(env, out);
        checkDatabaseUsers(env, strict, secretsRequired, out);
        if (strict) {
            checkStorageSettings(env, out);
            if (blankToNull(read(env, "hsp.command", out)) == null) {
                checkLoginMail(env, out); // an operator command sends no login code (AC-13.5)
            }
        }
        return out;
    }

    /** B-044: the key of the stored push tokens. A value that is no key stops every start; no message holds one. */
    private static void checkDataKey(Environment env, boolean required, List<String> out) {
        String key = read(env, "hsp.data-key.value", out);
        if (blankToNull(key) == null && !required) {
            return;
        }
        out.addAll(DataKeys.problems(key, read(env, "hsp.data-key.number", out), read(env, "hsp.data-key.old", out)));
    }

    /** B-102: one stolen or published secret must not open the others too. The messages name the settings, never a value. */
    private static void checkEverySecretIsAnother(Environment env, List<String> out) {
        List<String> names = new ArrayList<>(List.of(AUTH + "jwt-secret", AUTH + "hash-key", "hsp.db.binding-key", "HSP_DATA_KEY"));
        List<String> values = new ArrayList<>();
        List<String> unread = new ArrayList<>(); // reported where the setting itself is checked
        for (String key : List.of(AUTH + "jwt-secret", AUTH + "hash-key", "hsp.db.binding-key", "hsp.data-key.value")) {
            values.add(blankToNull(read(env, key, unread)));
        }
        String old = blankToNull(read(env, "hsp.data-key.old", unread));
        for (String entry : old == null ? new String[0] : old.split(",")) {
            names.add("HSP_DATA_KEY_OLD");
            values.add(blankToNull(entry.substring(entry.indexOf(':') + 1)));
        }
        for (int i = 0; i < values.size(); i++) {
            if (values.get(i) == null) {
                continue;
            }
            if (i >= 3 && isPublished(values.get(i))) { // the three others: checkSecret
                out.add(names.get(i) + PUBLISHED);
            }
            for (int j = i + 1; j < values.size(); j++) {
                if (values.get(j) != null && values.get(i).trim().equals(values.get(j).trim())) {
                    out.add(names.get(i) + " and " + names.get(j) + " must be different");
                }
            }
        }
    }

    private static final String PUBLISHED = " has a value that the repository publishes (for local use or a test only)";

    /** By its marker: every secret in a file of the repository begins with one of them; a data key begins with it when it is decoded. */
    private static boolean isPublished(String secret) {
        byte[] key = DataKeys.bytesOf(secret);
        return java.util.stream.Stream.of(secret.trim(), key == null ? "" : new String(key, StandardCharsets.UTF_8)).anyMatch(s -> s.startsWith(LOCAL_MARKER) || s.startsWith(SMOKE_MARKER));
    }

    private static final String PROXY = "server.tomcat.remoteip.internal-proxies";
    /** One IPv4 or one IPv6 address, with the length of the whole address or without one. */
    private static final java.util.regex.Pattern ONE_ADDRESS = java.util.regex.Pattern.compile("(\\d{1,3}(\\.\\d{1,3}){3}(/32)?)|([0-9a-fA-F]{0,4}(:[0-9a-fA-F]{0,4}){2,7}(/128)?)");

    /**
     * B-004 (ADR-019): with "native" the server believes the caller address that a trusted proxy sends. The defaults trust every private network, so anybody in one
     * could invent an address and every limit per network address would be gone. So the one address of the proxy must be set, in every profile.
     */
    private static void checkProxyAddress(Environment env, List<String> out) {
        String proxy = blankToNull(read(env, PROXY, out));
        if (proxy == null || !ONE_ADDRESS.matcher(proxy).matches()) {
            out.add(PROXY + " must be the one address of the proxy when server.forward-headers-strategy is native (no network, no list, no pattern)");
        }
        if (blankToNull(read(env, "server.tomcat.remoteip.trusted-proxies", out)) != null) {
            out.add("server.tomcat.remoteip.trusted-proxies must not be set: there is one proxy");
        }
        if (blankToNull(read(env, "server.tomcat.remoteip.remote-ip-header", out)) == null) {
            out.add("server.tomcat.remoteip.remote-ip-header must be set when server.forward-headers-strategy is native, or every caller has the address of the proxy");
        }
    }

    /** The number, or null when there is none or it cannot be read (that is reported where the setting itself is checked). */
    private static Integer wholeNumber(Environment env, String key) {
        try {
            String raw = blankToNull(read(env, key, new ArrayList<>()));
            return raw == null ? null : Integer.valueOf(raw.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** F-025 design 5.3: the mail limits with their defaults; 100 times the default is "switched off" and refused in strict mode. */
    private static final Map<String, Integer> MAIL_LIMITS = Map.of("login-per-day", 1000, "account-per-day", 160, "changed-per-day", 40, "other-per-day", 2000,
            "society-floor", 200, "account-society-floor", 20, "changed-society-floor", 5, "login-codes-per-address-hour", 10, "login-codes-kept-for-known", 2,
            "proof-codes-per-address-hour", 3);

    private static final String MAIL = "hsp.notification.email.";

    /** B-095: when all login codes of a mailbox were kept for known requests, nobody could log in on a new device. */
    private static void checkKeptLoginCodes(Environment env, List<String> out) {
        Integer all = wholeNumber(env, MAIL + "limits.login-codes-per-address-hour");
        Integer kept = wholeNumber(env, MAIL + "limits.login-codes-kept-for-known");
        int most = all == null ? 10 : all;
        int forKnown = kept == null ? 2 : kept;
        if (most > 0 && forKnown > 0 && forKnown >= most) { // a value below 1 has its own message
            out.add(MAIL + "limits.login-codes-kept-for-known must be smaller than login-codes-per-address-hour");
        }
    }

    /**
     * F-025 AC-13.1 (ADR-006 amendment 2026-12-27): login codes go by e-mail, so a strict server does not start when they could not be sent, or would
     * go to the mail server without encryption or without a login of its own. The host itself is looked at by {@code NotificationChannelGuard}.
     * Every message names the variable, never a value.
     */
    private static void checkLoginMail(Environment env, List<String> out) {
        if (!"email".equals(blankToNull(read(env, AUTH + "code-delivery", out)))) {
            out.add(AUTH + "code-delivery (HSP_CODE_DELIVERY) must be email");
        }
        if (!"true".equalsIgnoreCase(blankToNull(read(env, MAIL + "enabled", out)))) {
            out.add(MAIL + "enabled (HSP_MAIL_ENABLED) must be true: login codes go by e-mail");
        }
        if (!"smtp".equals(blankToNull(read(env, MAIL + "sender", out)))) {
            out.add(MAIL + "sender must be smtp");
        }
        if (com.hsp.common.contact.EmailAddress.parse(read(env, MAIL + "from-address", out)).isEmpty()) {
            out.add(MAIL + "from-address (HSP_MAIL_FROM) must be a valid e-mail address");
        }
        for (Map.Entry<String, String> setting : Map.of("host", "MAIL_HOST", "username", "MAIL_USERNAME", "password", "MAIL_PASSWORD").entrySet()) {
            if (blankToNull(read(env, "spring.mail." + setting.getKey(), out)) == null) {
                out.add("spring.mail." + setting.getKey() + " (" + setting.getValue() + ") is required: login codes go by e-mail");
            }
        }
        for (String key : List.of("login-per-day", "account-per-day", "changed-per-day", "other-per-day")) {
            if (blankToNull(read(env, MAIL + "limits." + key, out)) == null) {
                out.add(MAIL + "limits." + key + " must not be blank");
            }
        }
        // a map with dotted keys is not visible to getProperty in every notation, so it is read with the Binder
        Map<String, String> smtp;
        try {
            smtp = Binder.get(env).bind("spring.mail.properties", Bindable.mapOf(String.class, String.class)).orElse(Map.of());
        } catch (RuntimeException e) {
            out.add("spring.mail.properties cannot be read");
            return;
        }
        boolean startTls = isTrue(smtp.get("mail.smtp.starttls.enable")) && isTrue(smtp.get("mail.smtp.starttls.required"));
        if (!startTls && !isTrue(smtp.get("mail.smtp.ssl.enable"))) {
            out.add("The connection to the mail server must be encrypted: MAIL_SMTP_STARTTLS and MAIL_SMTP_STARTTLS_REQUIRED must be true "
                    + "(or mail.smtp.ssl.enable)");
        }
        if (!isTrue(smtp.get("mail.smtp.ssl.checkserveridentity"))) {
            out.add("spring.mail.properties: mail.smtp.ssl.checkserveridentity must be true");
        }
    }

    private static boolean isTrue(String value) {
        return value != null && "true".equalsIgnoreCase(value.trim());
    }

    private static final java.util.regex.Pattern PLAIN_DB_USER = java.util.regex.Pattern.compile("^[a-z_][a-z0-9_]{0,62}$");

    /** The operator command that runs the migrations (ADR-019). */
    public static final String MIGRATE = "migrate";

    /**
     * F-024 (ADR-012 D-12): the application connects as the application role, never as the table owner. The name of the application role is a Flyway
     * placeholder in a GRANT, so it must be a plain lower-case name. B-030 (ADR-019): only the migration step has the owner; a running server gets neither his
     * password nor the job. Both have the binding key. No value is printed except the variable names.
     */
    private static void checkDatabaseUsers(Environment env, boolean strict, boolean secretsRequired, List<String> out) {
        String appUser = blankToNull(read(env, "spring.datasource.username", out));
        String owner = blankToNull(read(env, "spring.flyway.user", out));
        if (appUser != null && owner != null && appUser.equalsIgnoreCase(owner)) {
            out.add("DB_USERNAME is the table owner (the same user as DB_OWNER_USERNAME); set DB_USERNAME to the application role, see README \"Database users\"");
        }
        if (appUser != null && !PLAIN_DB_USER.matcher(appUser).matches()) {
            out.add("DB_USERNAME must be a plain lower-case database user name");
        }
        boolean step = MIGRATE.equals(blankToNull(read(env, "hsp.command", out)));
        boolean atStart = !"false".equalsIgnoreCase(blankToNull(read(env, "hsp.db.migrate-at-start", out)));
        boolean password = blankToNull(read(env, "spring.flyway.password", out)) != null || blankToNull(read(env, "DB_OWNER_PASSWORD", out)) != null;
        String bindingKey = read(env, "hsp.db.binding-key", out);
        if (!step && strict && atStart) {
            out.add("hsp.db.migrate-at-start (HSP_DB_MIGRATE_AT_START) must be false: the migration is a step of its own, see README \"Server\"");
        } else if (secretsRequired && (step || atStart)) {
            if (owner == null) {
                out.add("DB_OWNER_USERNAME is required");
            }
            if (!password) {
                out.add("DB_OWNER_PASSWORD is required");
            }
        }
        if (!step && password && (strict || secretsRequired && !atStart)) {
            out.add("DB_OWNER_PASSWORD must not be given to the running application, only to the migration step");
        }
        if (step && secretsRequired || !step && !atStart) {
            checkSecret("hsp.db.binding-key (HSP_DB_BINDING_KEY)", bindingKey, strict, out);
        } else if (blankToNull(bindingKey) != null && secretsRequired) {
            checkSecret("hsp.db.binding-key (HSP_DB_BINDING_KEY)", bindingKey, strict, out);
        }
    }

    /** F-003 design 4.4: family limit and import limits; the upload limit of Spring must not be smaller than the import limit. */
    private static void checkFlatSettings(Environment env, boolean strict, List<String> out) {
        checkRange(env, "hsp.flat.max-family-per-household", 1, 50, strict, out);
        // F-025 AC-12.7, 12.8, 8.9: a limit that is switched off by a huge value is refused
        checkRange(env, "hsp.people.admin-actions-per-hour", 1, 500, strict, out);
        checkRange(env, "hsp.account.email-changes-per-day", 1, 20, strict, out);
        checkRange(env, "hsp.flat.family-refused-per-day", 1, 20, strict, out);
        checkRange(env, "hsp.flat.family-added-per-day", 1, 50, strict, out);
        checkRange(env, "hsp.flat.import.max-flat-rows", 1, 10_000, strict, out);
        checkRange(env, "hsp.flat.import.max-resident-rows", 1, 20_000, strict, out);
        multipartTakes(env, checkRange(env, "hsp.flat.import.max-file-bytes", 1, 10L * 1024 * 1024, strict, out), "hsp.flat.import.max-file-bytes", out);
    }

    /** The limits of Spring for a file must not be smaller than those of a feature. */
    private static void multipartTakes(Environment env, long maxBytes, String setting, List<String> out) {
        for (String key : List.of("spring.servlet.multipart.max-file-size", "spring.servlet.multipart.max-request-size")) {
            String raw = blankToNull(read(env, key, out));
            if (raw != null) {
                try {
                    if (maxBytes > 0 && org.springframework.util.unit.DataSize.parse(raw.trim()).toBytes() < maxBytes) {
                        out.add(key + " must be at least " + setting);
                    }
                } catch (IllegalArgumentException e) {
                    out.add(key + " is not a size");
                }
            }
        }
    }

    private static final String STATEMENTS = "hsp.statements.";

    /** F-012.1 (D-13, design 5.5): the sizes that keep reading a bank statement inside the memory of the server, and the pause that lets others have the billing lock. */
    private static void checkStatements(Environment env, boolean strict, List<String> out) {
        long file = checkRange(env, STATEMENTS + "max-file-bytes", 1024, 5L * 1024 * 1024, strict, out);
        checkRange(env, STATEMENTS + "max-rows", 1, 5_000, strict, out); // the save and the memory are measured for 5,000
        checkRange(env, STATEMENTS + "max-columns", 3, 40, strict, out);
        checkRange(env, STATEMENTS + "max-cell-chars", 200, 2_000, strict, out);
        long part = checkRange(env, STATEMENTS + "xlsx-max-part-bytes", 64 * 1024, 3L * 1024 * 1024, strict, out);
        long total = checkRange(env, STATEMENTS + "xlsx-max-total-bytes", 64 * 1024, 4L * 1024 * 1024, strict, out);
        if (part > 0 && total > 0 && total < part) {
            out.add(STATEMENTS + "xlsx-max-total-bytes must be at least xlsx-max-part-bytes");
        }
        checkRange(env, STATEMENTS + "reads-at-a-time", 1, 2, strict, out);
        checkRange(env, STATEMENTS + "record-step", 1, 100, strict, out);
        checkRange(env, STATEMENTS + "record-pause-every", 1, 20, strict, out);
        checkTime(env, STATEMENTS + "read-wait", Duration.ofSeconds(1), Duration.ofSeconds(30), strict, out);
        // a request that waits for the lock tries every 100 ms; a shorter pause would give it no chance
        checkTime(env, STATEMENTS + "record-pause", Duration.ofMillis(110), Duration.ofSeconds(1), strict, out);
        if (file <= 5L * 1024 * 1024) { // a larger one has its message already
            multipartTakes(env, file, STATEMENTS + "max-file-bytes", out);
        }
    }

    private static void checkTime(Environment env, String key, Duration least, Duration most, boolean strict, List<String> out) {
        Duration d = duration(env, key, out);
        if (d != null && (d.isNegative() || d.isZero() || strict && (d.compareTo(least) < 0 || d.compareTo(most) > 0))) {
            out.add(key + " must be between " + least.toMillis() + " ms and " + most.toMillis() + " ms");
        }
    }

    private static final String LIMITS = "hsp.limits.";
    /** B-004: the limits of heavy requests with the usual figure of one person; at most ten times as much, or the limit protects nothing. */
    private static final Map<String, Integer> PERSON_LIMITS = Map.ofEntries(Map.entry("flat-import-preview", 20), Map.entry("flat-import", 10),
            Map.entry("flat-import-error-file", 20), Map.entry("bill-run-preview", 6), Map.entry("reminder-preview", 6), Map.entry("reminder-send", 6), Map.entry("reads", 120),
            Map.entry("session-renewed-again", 60), Map.entry("heavy-picture", 5), Map.entry("statement-file", 60), Map.entry("statement-rows", 120),
            Map.entry("statement-match", 20), Map.entry("statement-record", 10));
    /** The ones that count the whole society too. */
    private static final Map<String, Integer> SOCIETY_LIMITS = Map.of("flat-import-preview", 60, "flat-import", 30, "flat-import-error-file", 60,
            "statement-file", 240);

    /** B-004: a limit that is zero, or switched off by a huge value or a short window, is refused. One that is missing stops the start in {@code LimitProperties}. */
    private static void checkRequestLimits(Environment env, boolean strict, List<String> out) {
        PERSON_LIMITS.forEach((name, usual) -> checkLimit(env, name, "person", usual, strict, out));
        SOCIETY_LIMITS.forEach((name, usual) -> checkLimit(env, name, "society", usual, strict, out));
        checkPlaces(env, strict, out);
        long usualBody = checkRange(env, "hsp.web.json-max-bytes", 64 * 1024, 1024 * 1024, strict, out); // a notice in JSON escapes needs 60 KB
        long largeBody = checkRange(env, "hsp.web.json-large-max-bytes", 1024 * 1024, 5L * 1024 * 1024, strict, out); // 5,000 rows need about 560 KB
        if (!strict && usualBody > 0 && largeBody > 0 && largeBody < usualBody) {
            out.add("hsp.web.json-large-max-bytes must be at least hsp.web.json-max-bytes"); // a strict profile: the two ranges see to it
        }
        checkRange(env, "hsp.web.json-max-string", 10_000, 1_000_000, strict, out); // the text of a notice: 5,000 characters, as emoji 10,000
    }

    /** B-107, B-120: what one person may have at the same moment. All of it together must leave a quarter of the connections to everybody else. */
    private static void checkPlaces(Environment env, boolean strict, List<String> out) {
        String running = LIMITS + "requests-at-a-time.running";
        String uploads = LIMITS + "file-transfers.uploads-at-a-time";
        String downloads = LIMITS + "file-transfers.downloads-at-a-time";
        long one = checkRange(env, running, 2, 8, strict, out);
        long two = checkRange(env, uploads, 1, 20, strict, out);
        long three = checkRange(env, downloads, 1, 20, strict, out);
        checkRange(env, LIMITS + "society-waits.waiting", 1, 5, strict, out);
        String waiting = LIMITS + "requests-at-a-time.waiting";
        if (!"0".equals(blankToNull(read(env, waiting, out)))) { // nobody waits: allowed
            checkRange(env, waiting, 0, 100, strict, out);
        }
        String wait = LIMITS + "requests-at-a-time.wait";
        Duration longest = duration(env, wait, out);
        if (longest != null && (longest.isNegative() || longest.isZero() || strict && (longest.compareTo(Duration.ofSeconds(1)) < 0 || longest.compareTo(Duration.ofSeconds(10)) > 0))) {
            out.add(wait + " must be between 1 and 10 seconds");
        }
        Integer pool = wholeNumber(env, POOL);
        if (strict && pool != null && one > 0 && two > 0 && three > 0 && 4 * (one + two + three) > 3L * pool) {
            out.add(running + ", " + uploads + " and " + downloads + " together must be at most three quarters of " + POOL + " (HSP_DB_POOL_SIZE)");
        }
    }

    private static final String POOL = "spring.datasource.hikari.maximum-pool-size";

    private static void checkLimit(Environment env, String name, String who, int usual, boolean strict, List<String> out) {
        checkRange(env, LIMITS + name + "." + who, 1, 10L * usual, strict, out);
        String key = LIMITS + name + "." + who + "-window";
        Duration window = duration(env, key, out);
        if (window != null && (window.isNegative() || window.isZero() || window.compareTo(Duration.ofHours(24)) > 0 || strict && window.compareTo(Duration.ofMinutes(1)) < 0)) {
            out.add(key + " must be between 1 minute and 24 hours");
        }
    }

    private static final String STORAGE = "hsp.storage.";
    private static final java.util.regex.Pattern BUCKET_NAME = java.util.regex.Pattern.compile("^[a-z0-9][a-z0-9.-]{2,62}$");
    /** The published values of .env.example and compose.yaml. */
    private static final Set<String> LOCAL_STORAGE_KEYS = Set.of("hsp_local_access", "hsp_local_secret_only");
    private static final int MIN_STORAGE_SECRET = 16;
    private static final Duration MIN_PENDING_TTL = Duration.ofHours(1);
    private static final Duration MAX_PENDING_TTL = Duration.ofHours(22);
    private static final long MAX_UPLOAD_BYTES = 5L * 1024 * 1024;

    /** F-007 design 5.1.7 (AC-9.8): the file store of a strict profile. The messages name the variable, never a value. */
    private static void checkStorageSettings(Environment env, List<String> out) {
        String endpoint = required(env, "endpoint", "S3_ENDPOINT", out);
        if (endpoint != null && !endpoint.startsWith("https://")) {
            out.add("S3_ENDPOINT must start with https://");
        }
        required(env, "region", "S3_REGION", out);
        String bucket = required(env, "bucket", "S3_BUCKET", out);
        if (bucket != null && !BUCKET_NAME.matcher(bucket).matches()) {
            out.add("S3_BUCKET is not a bucket name (3 to 63 small letters, digits, dots and dashes)");
        }
        checkStorageKey("S3_ACCESS_KEY", required(env, "access-key", "S3_ACCESS_KEY", out), out);
        String secret = required(env, "secret-key", "S3_SECRET_KEY", out);
        checkStorageKey("S3_SECRET_KEY", secret, out);
        if (secret != null && secret.length() < MIN_STORAGE_SECRET) {
            out.add("S3_SECRET_KEY must be at least " + MIN_STORAGE_SECRET + " characters long");
        }
        if ("true".equalsIgnoreCase(blankToNull(read(env, STORAGE + "create-bucket", out)))) {
            out.add(STORAGE + "create-bucket must not be true here; the operator makes the bucket");
        }
        Duration ttl = duration(env, STORAGE + "pending-ttl", out);
        if (ttl != null && (ttl.compareTo(MIN_PENDING_TTL) < 0 || ttl.compareTo(MAX_PENDING_TTL) > 0)) {
            out.add(STORAGE + "pending-ttl must be between 1 and 22 hours");
        }
        checkRange(env, STORAGE + "image.max-concurrent", 1, 8, true, out);
        // B-065: a server accepts a PDF only after the real virus check. No mode at all is "clamav"
        String scan = blankToNull(read(env, STORAGE + "scan.mode", out));
        if (scan != null && !scan.trim().equalsIgnoreCase("clamav")) {
            out.add(STORAGE + "scan.mode (HSP_SCAN_MODE) must be clamav; the stand-in checks nothing");
        }
        if (blankToNull(read(env, STORAGE + "scan.host", out)) == null) {
            out.add("HSP_SCAN_HOST is required (" + STORAGE + "scan.host): without a scan service no PDF is accepted");
        }
        checkRange(env, STORAGE + "scan.port", 1, 65535, true, out);
        for (String key : List.of("spring.servlet.multipart.max-file-size", "spring.servlet.multipart.max-request-size")) {
            String raw = blankToNull(read(env, key, out));
            try {
                if (raw != null && org.springframework.util.unit.DataSize.parse(raw).toBytes() < MAX_UPLOAD_BYTES) {
                    out.add(key + " must be at least 5MB (a bill file)");
                }
            } catch (IllegalArgumentException e) {
                // reported by checkFlatSettings
            }
        }
    }

    private static String required(Environment env, String key, String variable, List<String> out) {
        String value = blankToNull(read(env, STORAGE + key, out));
        if (value == null) {
            out.add(variable + " is required (" + STORAGE + key + ")");
        }
        return value;
    }

    private static void checkStorageKey(String variable, String value, List<String> out) {
        if (value != null && (LOCAL_STORAGE_KEYS.contains(value) || value.contains("local_only") || value.contains(LOCAL_MARKER))) {
            out.add(variable + " has the published local value");
        }
    }

    /** A whole number setting that must be in range; the range is checked only in strict mode. Returns the value, or -1 when absent or bad. */
    private static long checkRange(Environment env, String key, long min, long max, boolean strict, List<String> out) {
        String raw = blankToNull(read(env, key, out));
        if (raw == null) {
            return -1;
        }
        try {
            long n = Long.parseLong(raw.trim());
            if (n <= 0 || strict && (n < min || n > max)) {
                out.add(key + " must be between " + min + " and " + max);
            }
            return n;
        } catch (NumberFormatException e) {
            out.add(key + " must be a whole number");
            return -1;
        }
    }

    private static void checkSecret(String label, String value, boolean strict, List<String> out) {
        String name = label.substring(0, label.indexOf(' '));
        if (value == null || value.isBlank()) {
            out.add(label + " is required");
        } else if (value.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            out.add(name + " must be at least 32 bytes long");
        } else if (value.startsWith(LOCAL_MARKER) || strict && isPublished(value)) {
            out.add(name + PUBLISHED);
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

    private static boolean isBlank(Environment env, String key) {
        try {
            String v = env.getProperty(key);
            return v == null || v.isBlank();
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
