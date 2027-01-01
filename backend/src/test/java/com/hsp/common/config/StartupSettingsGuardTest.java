package com.hsp.common.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.mock.env.MockEnvironment;

/** AC-8.2 / ADR-007: every refusal of the start-up guard, and that the good values pass. */
class StartupSettingsGuardTest {

    private static final String JWT = "a-real-jwt-secret-with-more-than-32-bytes";
    private static final String HASH = "another-real-hash-key-with-32-bytes-plus";
    private static final String DATA_KEY = key("a-real-data-key");
    private static final String FORMER_DATA_KEY = key("a-former-data-key");
    private static final String STORAGE_SECRET = "a-real-storage-secret-key";
    private static final String MAIL_USER = "mail-user-never-printed";
    private static final String MAIL_PASSWORD = "mail-password-never-printed";
    private static final String SMTP = "spring.mail.properties.";
    private static final String BINDING_KEY = "binding-key-for-tests-0123456789abcdef";
    private static final String OWNER_PASSWORD = "owner-secret-never-printed";

    /** 32 bytes in base64, made from a word. */
    private static String key(String word) {
        return java.util.Base64.getEncoder().encodeToString(java.util.Arrays.copyOf(word.getBytes(java.nio.charset.StandardCharsets.UTF_8), 32));
    }

    private static void limits(MockEnvironment env) {
        Map.of("flat-import-preview", 20, "flat-import", 10, "flat-import-error-file", 20, "bill-run-preview", 6, "reminder-preview", 6, "reminder-send", 6, "reads", 120, "session-renewed-again", 60, "heavy-picture", 5)
                .forEach((name, most) -> {
                    env.setProperty("hsp.limits." + name + ".person", String.valueOf(most));
                    env.setProperty("hsp.limits." + name + ".person-window", "1m");
                });
        env.setProperty("hsp.limits.flat-import.society", "30");
        env.setProperty("hsp.limits.flat-import.society-window", "1h");
        env.setProperty("spring.datasource.hikari.maximum-pool-size", "20");
        env.setProperty("hsp.limits.requests-at-a-time.running", "4");
        env.setProperty("hsp.limits.requests-at-a-time.waiting", "46");
        env.setProperty("hsp.limits.requests-at-a-time.wait", "5s");
        env.setProperty("hsp.limits.society-waits.waiting", "3");
        env.setProperty("hsp.limits.file-transfers.uploads-at-a-time", "3");
        env.setProperty("hsp.limits.file-transfers.downloads-at-a-time", "8");
        env.setProperty("hsp.web.json-max-bytes", "65536");
        env.setProperty("hsp.web.json-large-max-bytes", "1048576");
        env.setProperty("hsp.web.json-max-string", "20000");
    }

    /** B-004: a limit that protects nothing is refused; the border values pass. */
    @ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"hsp.limits.reads.person, 0, 1201, 1200", "hsp.limits.flat-import.person, -1, 101, 100", "hsp.limits.flat-import.society, 0, 301, 300",
            "hsp.limits.session-renewed-again.person, 0, 601, 600", "hsp.limits.statement-file.person, 0, 601, 600", "hsp.limits.statement-file.society, 0, 2401, 2400",
            "hsp.statements.max-file-bytes, 0, 5242881, 5242880", "hsp.statements.max-rows, 0, 5001, 5000", "hsp.statements.max-columns, 0, 41, 40", "hsp.statements.max-cell-chars, 0, 2001, 2000",
            "hsp.statements.xlsx-max-part-bytes, 0, 3145729, 3145728", "hsp.statements.xlsx-max-total-bytes, 0, 4194305, 4194304", "hsp.statements.reads-at-a-time, 0, 3, 2",
            "hsp.statements.read-wait, 0s, 31s, 30s", "hsp.statements.record-step, 0, 101, 100", "hsp.statements.record-pause, 100ms, 1001ms, 110ms", "hsp.statements.record-pause-every, 0, 21, 20",
            "hsp.limits.reads.person-window, 59s, 25h, 24h", "hsp.limits.flat-import.society-window, 0s, 2d, 1m",
            "hsp.limits.requests-at-a-time.running, 0, 9, 2", "hsp.limits.requests-at-a-time.waiting, -1, 101, 0",
            "hsp.limits.requests-at-a-time.wait, 999ms, 11s, 10s", "hsp.limits.society-waits.waiting, 0, 6, 5", "hsp.limits.file-transfers.uploads-at-a-time, 0, 21, 1", "hsp.limits.file-transfers.downloads-at-a-time, 0, 21, 1",
            "hsp.web.json-max-bytes, 65535, 1048577, 65536", "hsp.web.json-large-max-bytes, 1048575, 5242881, 5242880", "hsp.web.json-max-string, 9999, 1000001, 10000"})
    void theRequestLimitsHaveRanges(String key, String tooSmall, String tooLarge, String border) {
        for (String bad : List.of(tooSmall, tooLarge, "many")) {
            MockEnvironment env = strict();
            env.setProperty("spring.datasource.hikari.maximum-pool-size", "100"); // the figures of one person together: the next test
            env.setProperty(key, bad);
            assertThat(StartupSettingsGuard.problems(env)).as(key + "=" + bad).hasSize(1).first().asString().startsWith(key);
        }
        MockEnvironment env = strict();
        env.setProperty(key, border);
        assertThat(StartupSettingsGuard.problems(env)).as(key + "=" + border).isEmpty();
    }

    /** AC-B120.10: one person can never use most of the connections, whatever the figures are. */
    @Test
    void onePersonLeavesAQuarterOfTheConnections() {
        assertThat(StartupSettingsGuard.problems(strict())).as("4 + 3 + 8 of 20").isEmpty();
        for (String[] change : new String[][] {{"hsp.limits.requests-at-a-time.running", "5"}, {"hsp.limits.file-transfers.uploads-at-a-time", "4"},
                {"hsp.limits.file-transfers.downloads-at-a-time", "9"}, {"spring.datasource.hikari.maximum-pool-size", "19"}}) {
            MockEnvironment env = strict();
            env.setProperty(change[0], change[1]);
            assertThat(StartupSettingsGuard.problems(env)).as(change[0]).singleElement().asString().contains("hsp.limits.requests-at-a-time.running",
                    "hsp.limits.file-transfers.uploads-at-a-time", "hsp.limits.file-transfers.downloads-at-a-time", "spring.datasource.hikari.maximum-pool-size");
        }
    }

    private static MockEnvironment strict() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");
        env.setProperty("hsp.auth.jwt-secret", JWT);
        env.setProperty("hsp.auth.hash-key", HASH);
        env.setProperty("hsp.data-key.value", DATA_KEY);
        env.setProperty("hsp.data-key.number", "1");
        env.setProperty("hsp.auth.cookie-secure", "true");
        env.setProperty("hsp.auth.code-delivery", "email");
        // all limits as in application.yml: in strict mode a blank limit is refused
        Map.ofEntries(Map.entry("code-ttl", "5m"), Map.entry("code-max-tries", "5"), Map.entry("resend-after", "60s"),
                Map.entry("codes-per-number-hour", "5"), Map.entry("codes-per-number-day", "10"),
                Map.entry("codes-per-address-hour", "30"), Map.entry("codes-per-number-address-hour", "3"), Map.entry("codes-per-number-address-day", "5"),
                Map.entry("device-reserve-per-day", "3"), Map.entry("device-ttl", "90d"), Map.entry("wrong-codes-per-address-hour", "20"),
                Map.entry("wrong-codes-per-address-day", "60"), Map.entry("wrong-codes-warn-day", "100"),
                Map.entry("access-ttl", "10m"), Map.entry("reuse-window", "30s"), Map.entry("reuse-max-uses", "10"),
                Map.entry("idle-web", "7d"), Map.entry("idle-mobile", "30d"), Map.entry("session-max", "90d"),
                Map.entry("invite-ttl", "30d"))
                .forEach((k, v) -> env.setProperty("hsp.auth." + k, v));
        env.setProperty("hsp.security.public-paths[0]", "/actuator/health/**");
        env.setProperty("server.forward-headers-strategy", "none");
        // F-025: login codes go by e-mail
        env.setProperty("hsp.notification.email.enabled", "true");
        env.setProperty("hsp.notification.email.sender", "smtp");
        env.setProperty("hsp.notification.email.from-address", "no-reply@example.in");
        env.setProperty("hsp.notification.email.limits.login-per-day", "1000");
        env.setProperty("hsp.notification.email.limits.account-per-day", "160");
        env.setProperty("hsp.notification.email.limits.changed-per-day", "40");
        env.setProperty("hsp.notification.email.limits.other-per-day", "2000");
        env.setProperty("spring.mail.host", "smtp.example.in");
        env.setProperty("spring.mail.username", MAIL_USER);
        env.setProperty("spring.mail.password", MAIL_PASSWORD);
        env.setProperty(SMTP + "[mail.smtp.starttls.enable]", "true");
        env.setProperty(SMTP + "[mail.smtp.starttls.required]", "true");
        env.setProperty(SMTP + "[mail.smtp.ssl.checkserveridentity]", "true");
        env.setProperty("hsp.web-app-url", "https://app.example.in");
        env.setProperty("hsp.cors.allowed-origins", "https://app.example.in");
        // F-024, B-030: the application role; the owner of the tables belongs to the migration step only
        env.setProperty("spring.datasource.username", "hsp_app");
        env.setProperty("hsp.db.migrate-at-start", "false");
        env.setProperty("hsp.db.binding-key", BINDING_KEY);
        // F-007: the file store
        env.setProperty("hsp.storage.endpoint", "https://storage.example.in");
        env.setProperty("hsp.storage.region", "ap-south-1");
        env.setProperty("hsp.storage.bucket", "hsp-files");
        env.setProperty("hsp.storage.access-key", "a-real-access-key");
        env.setProperty("hsp.storage.secret-key", STORAGE_SECRET);
        env.setProperty("hsp.storage.create-bucket", "false");
        env.setProperty("hsp.storage.pending-ttl", "12h");
        env.setProperty("hsp.storage.image.max-concurrent", "2");
        env.setProperty("hsp.storage.scan.mode", "clamav");
        env.setProperty("hsp.storage.scan.host", "scan");
        env.setProperty("hsp.storage.scan.port", "3310");
        env.setProperty("spring.servlet.multipart.max-file-size", "5MB");
        env.setProperty("spring.servlet.multipart.max-request-size", "6MB");
        // B-004: the request limits
        limits(env);
        return env;
    }

    @Test
    void goodStrictSettingsPass() {
        assertThat(StartupSettingsGuard.problems(strict())).isEmpty();
    }

    private static final List<String> SECRETS = List.of("hsp.auth.jwt-secret", "hsp.auth.hash-key", "hsp.db.binding-key", "hsp.data-key.value");

    /** AC-B102.1: every pair of secrets with the same value is refused; the line names the two settings and no value. */
    @Test
    void noTwoSecretsAreEqual() {
        for (int i = 0; i < SECRETS.size(); i++) {
            for (int j = i + 1; j < SECRETS.size(); j++) {
                for (String profile : new String[] {"prod", "staging", null}) {
                    MockEnvironment env = strict();
                    env.setActiveProfiles(profile == null ? new String[0] : new String[] {profile});
                    env.setProperty(SECRETS.get(i), DATA_KEY); // the only one of the four that is a good value for each
                    env.setProperty(SECRETS.get(j), DATA_KEY + (j < 3 ? " " : "")); // a space more is no other secret
                    if (i != 3 && j != 3) {
                        env.setProperty("hsp.data-key.value", FORMER_DATA_KEY);
                    }
                    List<String> names = SECRETS.stream().map(s -> s.equals("hsp.data-key.value") ? "HSP_DATA_KEY" : s).toList();
                    assertThat(StartupSettingsGuard.problems(env)).containsExactly(names.get(i) + " and " + names.get(j) + " must be different");
                }
            }
        }
        MockEnvironment env = strict();
        env.setProperty("hsp.data-key.number", "2");
        env.setProperty("hsp.data-key.old", "1:" + DATA_KEY);
        assertThat(StartupSettingsGuard.problems(env)).as("a new key that is the former one").containsExactly("HSP_DATA_KEY and HSP_DATA_KEY_OLD must be different");
    }

    /** AC-B102.2, .3: every secret in the files that the repository publishes is refused on a server, and only there. */
    @Test
    void noSecretIsAPublishedValue() throws Exception {
        java.util.Set<String> published = new java.util.TreeSet<>();
        for (String file : List.of("../.env.example", "../infra/server/.env.example", "../infra/server/.env.smoke", "../README.md", "src/main/resources/application-local.yml",
                "src/main/resources/application-dev.yml", "src/main/resources/application.yml", "src/main/resources/application-test.yml")) {
            String text = java.nio.file.Files.readString(java.nio.file.Path.of(file));
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?im)^[\\s#|`]*(?:HSP_JWT_SECRET|HSP_AUTH_HASH_KEY|HSP_DB_BINDING_KEY|HSP_DATA_KEY|jwt-secret|hash-key|binding-key|value)`?[ \\t]*[=:][ \\t]*(?:\\$\\{\\w+:)?([^\\s}$`]+)").matcher(text);
            while (m.find()) {
                published.add(m.group(1));
            }
        }
        assertThat(published).as("the files were read").contains("local-only-jwt-secret-0123456789abcdef-hsp", "local-only-hash-key-0123456789abcdef-hsp", "smoke-only-jwt-secret-0123456789abcdef",
                "smoke-only-hash-key-0123456789abcdef", "smoke-only-binding-key-0123456789abcdef").hasSizeGreaterThanOrEqualTo(10);
        for (String value : published) {
            boolean dataKey = com.hsp.common.security.DataKeys.bytesOf(value) != null;
            for (String setting : dataKey ? SECRETS : SECRETS.subList(0, 3)) {
                MockEnvironment env = strict();
                env.setProperty(setting, value);
                assertThat(StartupSettingsGuard.problems(env)).as(setting + " = " + value).singleElement().asString().contains("has a value that the repository publishes").doesNotContain(value);
            }
            if (value.startsWith("smoke-only-")) {
                MockEnvironment dev = strict();
                dev.setActiveProfiles("dev");
                dev.setProperty("hsp.auth.jwt-secret", value);
                assertThat(StartupSettingsGuard.problems(dev)).as("smoke.sh runs in dev").noneMatch(p -> p.contains("jwt-secret"));
            }
            // the step migrate gets the binding key only
            MockEnvironment step = new MockEnvironment();
            step.setActiveProfiles("prod");
            step.setProperty("hsp.command", "migrate");
            step.setProperty("spring.datasource.username", "hsp_app");
            step.setProperty("spring.flyway.user", "hsp_owner");
            step.setProperty("spring.flyway.password", OWNER_PASSWORD);
            step.setProperty("hsp.db.binding-key", value);
            assertThat(StartupSettingsGuard.problems(step)).as(value).singleElement().asString().startsWith("hsp.db.binding-key has a value");
        }
        MockEnvironment old = strict();
        old.setProperty("hsp.data-key.number", "2");
        old.setProperty("hsp.data-key.old", "1:bG9jYWwtb25seS0AAAAAAAAAAAAAAAAAAAAAAAAAAAA=");
        assertThat(StartupSettingsGuard.problems(old)).containsExactly("HSP_DATA_KEY_OLD has a value that the repository publishes (for local use or a test only)");
    }

    /** B-044: a change of the key: the new one with a new number and the former ones beside it. In dev the key is needed too, and the local one is allowed there. */
    @Test
    void formerDataKeysAreAllowedAndDevNeedsAKey() {
        MockEnvironment env = strict();
        env.setProperty("hsp.data-key.number", "3");
        env.setProperty("hsp.data-key.old", " 1:" + FORMER_DATA_KEY + " , 2:" + key("one-more-former-key") + " ");
        assertThat(StartupSettingsGuard.problems(env)).isEmpty();
        env.setActiveProfiles("dev");
        assertThat(StartupSettingsGuard.problems(env)).noneMatch(p -> p.contains("HSP_DATA_KEY"));
        env.setProperty("hsp.data-key.value", "bG9jYWwtb25seS0AAAAAAAAAAAAAAAAAAAAAAAAAAAA=");
        assertThat(StartupSettingsGuard.problems(env)).noneMatch(p -> p.contains("HSP_DATA_KEY"));
        env.setProperty("hsp.data-key.value", "");
        assertThat(StartupSettingsGuard.problems(env)).contains("HSP_DATA_KEY is required");
        // the settings of a developer may lack it (application-local.yml has one), but a wrong one is told
        env.setActiveProfiles("local");
        assertThat(StartupSettingsGuard.problems(env)).noneMatch(p -> p.contains("HSP_DATA_KEY"));
        env.setProperty("hsp.data-key.value", "wrong");
        assertThat(StartupSettingsGuard.problems(env)).anyMatch(p -> p.startsWith("HSP_DATA_KEY must be"));
    }

    @Test
    void localAndTestNeedNoSecretsInTheEnvironment() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("local");
        env.setProperty("hsp.auth.jwt-secret", "local-only-jwt-secret-0123456789abcdef-hsp");
        env.setProperty("hsp.auth.cookie-secure", "false");
        env.setProperty("hsp.auth.code-delivery", "email");
        env.setProperty("hsp.cors.allowed-origins", "http://localhost:3000");
        assertThat(StartupSettingsGuard.problems(env)).isEmpty();
    }

    /** F-024 AC-2.5, B-030: whoever migrates needs the owner: dev at its start, and the command in every profile that needs secrets. */
    @Test
    void ownerVariablesAreRequiredForWhoeverMigrates() {
        MockEnvironment dev = strict();
        dev.setActiveProfiles("dev");
        dev.setProperty("hsp.db.migrate-at-start", "true");
        assertThat(StartupSettingsGuard.problems(dev)).containsExactly("DB_OWNER_USERNAME is required", "DB_OWNER_PASSWORD is required");
        for (String[] profile : new String[][] {{"prod"}, {"staging"}, {"dev"}, {}}) {
            // the step gets the settings of the database and nothing else
            MockEnvironment step = new MockEnvironment();
            step.setActiveProfiles(profile);
            step.setProperty("hsp.command", "migrate");
            step.setProperty("spring.datasource.username", "hsp_app");
            assertThat(StartupSettingsGuard.problems(step)).as(String.join(",", profile)).hasSize(3).contains("DB_OWNER_USERNAME is required", "DB_OWNER_PASSWORD is required")
                    .anyMatch(p -> p.contains("HSP_DB_BINDING_KEY"));
            step.setProperty("spring.flyway.user", "hsp_owner");
            step.setProperty("spring.flyway.password", OWNER_PASSWORD);
            step.setProperty("hsp.db.binding-key", BINDING_KEY);
            assertThat(StartupSettingsGuard.problems(step)).as(String.join(",", profile)).isEmpty();
        }
    }

    /** B-030, AC-B030.2, .3: a server neither migrates at its start nor holds the owner's password, also not in an unused variable. */
    @Test
    void aServerNeitherMigratesNorHoldsTheOwnersPassword() {
        for (String[] profile : new String[][] {{"prod"}, {"staging"}, {}}) {
            MockEnvironment env = strict();
            env.setActiveProfiles(profile);
            env.setProperty("hsp.db.migrate-at-start", "true");
            assertThat(StartupSettingsGuard.problems(env)).singleElement().asString().contains("HSP_DB_MIGRATE_AT_START").contains("must be false");
            env.setProperty("hsp.db.migrate-at-start", "false");
            for (String name : List.of("spring.flyway.password", "DB_OWNER_PASSWORD")) {
                env.setProperty(name, OWNER_PASSWORD);
                assertThat(StartupSettingsGuard.problems(env)).as(name).singleElement().asString().contains("must not be given to the running application").doesNotContain(OWNER_PASSWORD);
                env.setProperty(name, "");
            }
            for (String bad : List.of("", "short", "local-only-0123456789012345678901234567890")) {
                env.setProperty("hsp.db.binding-key", bad);
                assertThat(StartupSettingsGuard.problems(env)).as(bad).singleElement().asString().startsWith("hsp.db.binding-key ");
            }
        }
    }

    /** B-004, AC-B004.14: only the one address of the proxy is believed. */
    @ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource(value = {"172.30.0.2|true", "172.30.0.2/32|true", "fd00::2|true", "fd00::2/128|true", "|false", "172.30.0.0/16|false",
            "10.0.0.0/8,172.30.0.2|false", "172.30.0.2,172.30.0.3|false", "172\\.30\\.0\\.2|false", ".*|false", "fd00::/64|false", "proxy|false"}, delimiter = '|')
    void theProxyIsOneAddress(String address, boolean allowed) {
        for (String profile : List.of("prod", "dev")) {
            MockEnvironment env = strict();
            env.setActiveProfiles(profile);
            env.setProperty("server.forward-headers-strategy", "native");
            env.setProperty("server.tomcat.remoteip.remote-ip-header", "X-Forwarded-For");
            env.setProperty("server.tomcat.remoteip.internal-proxies", address == null ? "" : address);
            assertThat(StartupSettingsGuard.problems(env)).as(address + " " + profile).hasSize(allowed ? 0 : 1).allMatch(p -> p.contains("the one address of the proxy"));
        }
    }

    /** B-073: the operator's address is one address or none. */
    @Test
    void theOperatorAddressIsOneAddressOrNone() {
        MockEnvironment env = strict();
        for (String good : List.of("", "operator@example.in")) {
            env.setProperty("hsp.ops.operator-email", good);
            assertThat(StartupSettingsGuard.problems(env)).isEmpty();
        }
        for (String bad : List.of("operator", "a@example.in, b@example.in", "a@example.in\r\nBcc: b@example.in")) {
            env.setProperty("hsp.ops.operator-email", bad);
            assertThat(StartupSettingsGuard.problems(env)).singleElement().asString().contains("HSP_OPERATOR_EMAIL").doesNotContain("example.in");
        }
    }

    /** F-024 AC-2.5: local and test have defaults (application-local.yml, application-test.yml), nothing is required of the environment. */
    @Test
    void localAndTestHaveOwnerDefaults() {
        for (String profile : List.of("local", "test")) {
            MockEnvironment env = new MockEnvironment();
            env.setActiveProfiles(profile);
            env.setProperty("hsp.auth.jwt-secret", "local-only-jwt-secret-0123456789abcdef-hsp");
            env.setProperty("hsp.auth.cookie-secure", "false");
            env.setProperty("hsp.auth.code-delivery", "email");
            env.setProperty("hsp.cors.allowed-origins", "http://localhost:3000");
            env.setProperty("spring.datasource.username", "hsp_app");
            assertThat(StartupSettingsGuard.problems(env)).as(profile).isEmpty();
        }
        // the shipped files give the defaults
        org.springframework.boot.env.YamlPropertySourceLoader loader = new org.springframework.boot.env.YamlPropertySourceLoader();
        try {
            var local = loader.load("local", new org.springframework.core.io.ClassPathResource("application-local.yml")).get(0);
            assertThat(local.getProperty("spring.flyway.user")).isEqualTo("${DB_OWNER_USERNAME:hsp}");
            assertThat(local.getProperty("spring.datasource.username")).isEqualTo("${DB_USERNAME:hsp_app}");
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** F-024 AC-2.5: no password is printed. */
    @Test
    void noValueIsPrinted() {
        MockEnvironment env = strict();
        env.setProperty("spring.flyway.user", "hsp_owner");
        env.setProperty("spring.flyway.password", OWNER_PASSWORD);
        env.setProperty("spring.datasource.username", "hsp_owner");
        env.setProperty("hsp.auth.jwt-secret", "x");
        assertThat(String.join("|", StartupSettingsGuard.problems(env))).doesNotContain(OWNER_PASSWORD).doesNotContain(JWT).doesNotContain("hsp_owner");
    }

    /** F-024 AC-2.6. */
    @Test
    void theOwnerAsAppUserIsRefusedInEveryProfile() {
        for (String profile : List.of("local", "test", "dev", "staging", "prod")) {
            MockEnvironment env = strict();
            env.setActiveProfiles(profile);
            env.setProperty("hsp.auth.cookie-secure", "true");
            env.setProperty("hsp.auth.code-delivery", "email");
            env.setProperty("spring.flyway.user", "hsp_owner");
            env.setProperty("spring.datasource.username", "HSP_Owner");
            assertThat(StartupSettingsGuard.problems(env)).as(profile).anyMatch(p -> p.startsWith("DB_USERNAME is the table owner") && p.contains("README"));
        }
    }

    /** F-024 AC-2.6, K-9: the name is a Flyway placeholder inside a GRANT, so only a plain name passes. */
    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"Hsp_App", "hsp app", "hsp;drop", "hsp\"app", "1app", "a-b", "x'y"})
    void anAppUserThatIsNotAPlainNameIsRefused(String name) {
        MockEnvironment env = strict();
        env.setProperty("spring.datasource.username", name);
        assertThat(StartupSettingsGuard.problems(env)).contains("DB_USERNAME must be a plain lower-case database user name");
    }

    /** F-007: outside staging and production the local storage keys of .env.example are fine, and a missing storage does not stop the start. */
    @Test
    void localTestAndDevMayUseTheLocalStorage() {
        for (String profile : List.of("local", "test", "dev")) {
            MockEnvironment env = strict();
            env.setActiveProfiles(profile);
            env.setProperty("hsp.storage.endpoint", "http://localhost:9000");
            env.setProperty("hsp.storage.access-key", "hsp_local_access");
            env.setProperty("hsp.storage.secret-key", "hsp_local_secret_only");
            env.setProperty("hsp.storage.create-bucket", "true");
            assertThat(StartupSettingsGuard.problems(env)).as(profile).isEmpty();
            env.setProperty("hsp.storage.endpoint", "");
            assertThat(StartupSettingsGuard.problems(env)).as(profile).isEmpty();
        }
    }

    static Stream<Arguments> refusals() {
        return Stream.of(
                refusal("no profile at all is strict (no secrets)", e -> {
                    e.setActiveProfiles();
                    e.setProperty("hsp.auth.jwt-secret", "");
                }, "jwt-secret"),
                refusal("jwt secret missing", e -> e.setProperty("hsp.auth.jwt-secret", ""), "jwt-secret (HSP_JWT_SECRET) is required"),
                refusal("jwt secret too short", e -> e.setProperty("hsp.auth.jwt-secret", "short"), "at least 32 bytes"),
                refusal("jwt secret is the local value",
                        e -> e.setProperty("hsp.auth.jwt-secret", "local-only-jwt-secret-0123456789abcdef-hsp"), "value that the repository publishes"),
                refusal("hash key missing", e -> e.setProperty("hsp.auth.hash-key", ""), "hash-key (HSP_AUTH_HASH_KEY) is required"),
                // B-044: the key of the push tokens
                refusal("data key missing", e -> e.setProperty("hsp.data-key.value", " "), "HSP_DATA_KEY is required"),
                refusal("data key too short", e -> e.setProperty("hsp.data-key.value", "c2hvcnQ="), "HSP_DATA_KEY must be exactly 32 bytes in base64"),
                refusal("data key too long", e -> e.setProperty("hsp.data-key.value", java.util.Base64.getEncoder().encodeToString(new byte[33])), "HSP_DATA_KEY must be exactly 32 bytes"),
                refusal("data key no base64", e -> e.setProperty("hsp.data-key.value", JWT), "HSP_DATA_KEY must be exactly 32 bytes in base64"),
                refusal("data key is the local value", e -> e.setProperty("hsp.data-key.value", "bG9jYWwtb25seS0AAAAAAAAAAAAAAAAAAAAAAAAAAAA="), "HSP_DATA_KEY has a value that the repository publishes"),
                refusal("number of the data key 0", e -> e.setProperty("hsp.data-key.number", "0"), "HSP_DATA_KEY_ID must be a whole number between 1 and 32767"),
                refusal("number of the data key too large", e -> e.setProperty("hsp.data-key.number", "32768"), "HSP_DATA_KEY_ID must be"),
                refusal("number of the data key 1e2", e -> e.setProperty("hsp.data-key.number", "1e2"), "HSP_DATA_KEY_ID must be"),
                refusal("former key without its number", e -> e.setProperty("hsp.data-key.old", FORMER_DATA_KEY), "HSP_DATA_KEY_OLD must be a list of number:key"),
                refusal("former key with the number of the new one", e -> e.setProperty("hsp.data-key.old", "1:" + FORMER_DATA_KEY), "a new key needs a new number"),
                refusal("hash key equal to jwt secret", e -> e.setProperty("hsp.auth.hash-key", JWT), "must be different"),
                refusal("cookie not secure", e -> e.setProperty("hsp.auth.cookie-secure", "false"), "cookie-secure must be true"),
                refusal("mail catcher in strict mode", e -> e.setProperty("hsp.auth.code-delivery", "mail-catcher"), "code-delivery (HSP_CODE_DELIVERY) must be email"),
                refusal("no code delivery", e -> e.setProperty("hsp.auth.code-delivery", ""), "code-delivery (HSP_CODE_DELIVERY) must be email"),
                refusal("web url missing", e -> e.setProperty("hsp.web-app-url", ""), "web-app-url (HSP_WEB_APP_URL) is required"),
                refusal("web url over http", e -> e.setProperty("hsp.web-app-url", "http://app.example.in"), "web-app-url must start with https://"),
                refusal("cors star", e -> e.setProperty("hsp.cors.allowed-origins", "*"), "must not contain *"),
                refusal("cors unresolved placeholder", e -> e.setProperty("hsp.cors.allowed-origins", "${HSP_CORS_ALLOWED_ORIGINS}"), "placeholder"),
                refusal("cors empty", e -> e.setProperty("hsp.cors.allowed-origins", ""), "must not be empty"),
                refusal("cors http", e -> e.setProperty("hsp.cors.allowed-origins", "https://a.example,http://b.example"), "must start with https://"),
                refusal("access token too long", e -> e.setProperty("hsp.auth.access-ttl", "1h"), "at most 15 minutes"),
                refusal("access token zero", e -> e.setProperty("hsp.auth.access-ttl", "0s"), "access-ttl must be positive"),
                refusal("negative idle limit", e -> e.setProperty("hsp.auth.idle-web", "-1d"), "idle-web must be positive"),
                refusal("bad duration", e -> e.setProperty("hsp.auth.code-ttl", "soon"), "code-ttl is not a valid duration"),
                refusal("zero tries", e -> e.setProperty("hsp.auth.code-max-tries", "0"), "code-max-tries must be positive"),
                refusal("tries not a number", e -> e.setProperty("hsp.auth.codes-per-number-day", "many"), "must be a whole number"),
                refusal("code valid too long", e -> e.setProperty("hsp.auth.code-ttl", "1h"), "code-ttl must be at most"),
                refusal("a million tries per code", e -> e.setProperty("hsp.auth.code-max-tries", "1000000"), "code-max-tries must be at most 10"),
                refusal("codes per number and hour", e -> e.setProperty("hsp.auth.codes-per-number-hour", "11"), "codes-per-number-hour must be at most 10"),
                refusal("codes per number and day", e -> e.setProperty("hsp.auth.codes-per-number-day", "21"), "codes-per-number-day must be at most 20"),
                refusal("codes per address", e -> e.setProperty("hsp.auth.codes-per-address-hour", "301"), "codes-per-address-hour must be at most 300"),
                refusal("codes per number and address, hour", e -> e.setProperty("hsp.auth.codes-per-number-address-hour", "11"), "codes-per-number-address-hour must be at most 10"),
                refusal("codes per number and address, day", e -> e.setProperty("hsp.auth.codes-per-number-address-day", "20"), "codes-per-number-address-day must be at most 19"),
                refusal("one address may use up the day of a number", e -> e.setProperty("hsp.auth.codes-per-number-address-day", "10"), "codes-per-number-address-day must be less than hsp.auth.codes-per-number-day"),
                refusal("no limit per number and address", e -> e.setProperty("hsp.auth.codes-per-number-address-day", ""), "codes-per-number-address-day must not be blank"),
                refusal("reserve of a known device", e -> e.setProperty("hsp.auth.device-reserve-per-day", "6"), "device-reserve-per-day must be at most 5"),
                refusal("a device known for longer than it is kept", e -> e.setProperty("hsp.auth.device-ttl", "91d"), "device-ttl must be at most"),
                refusal("actions of a Society Admin", e -> e.setProperty("hsp.people.admin-actions-per-hour", "501"), "hsp.people.admin-actions-per-hour must be between 1 and 500"),
                refusal("refused family members", e -> e.setProperty("hsp.flat.family-refused-per-day", "21"), "hsp.flat.family-refused-per-day must be between 1 and 20"),
                refusal("added family members", e -> e.setProperty("hsp.flat.family-added-per-day", "51"), "hsp.flat.family-added-per-day must be between 1 and 50"),
                refusal("changes of the own address", e -> e.setProperty("hsp.account.email-changes-per-day", "0"), "hsp.account.email-changes-per-day must be between 1 and 20"),
                refusal("wrong codes per address and hour", e -> e.setProperty("hsp.auth.wrong-codes-per-address-hour", "101"), "wrong-codes-per-address-hour must be at most 100"),
                refusal("wrong codes per address and day", e -> e.setProperty("hsp.auth.wrong-codes-per-address-day", "301"), "wrong-codes-per-address-day must be at most 300"),
                refusal("warning limit", e -> e.setProperty("hsp.auth.wrong-codes-warn-day", "1001"), "wrong-codes-warn-day must be at most 1000"),
                refusal("reuse window of 90 days", e -> e.setProperty("hsp.auth.reuse-window", "90d"), "reuse-window must be at most"),
                refusal("reuse uses", e -> e.setProperty("hsp.auth.reuse-max-uses", "21"), "reuse-max-uses must be at most 20"),
                refusal("web idle", e -> e.setProperty("hsp.auth.idle-web", "31d"), "idle-web must be at most"),
                refusal("mobile idle", e -> e.setProperty("hsp.auth.idle-mobile", "91d"), "idle-mobile must be at most"),
                refusal("session max", e -> e.setProperty("hsp.auth.session-max", "181d"), "session-max must be at most"),
                refusal("invite ttl", e -> e.setProperty("hsp.auth.invite-ttl", "91d"), "invite-ttl must be at most"),
                refusal("resend after too short", e -> e.setProperty("hsp.auth.resend-after", "5s"), "resend-after must be at least 30 seconds"),
                refusal("blank count", e -> e.setProperty("hsp.auth.code-max-tries", " "), "code-max-tries must not be blank"),
                refusal("blank duration", e -> e.setProperty("hsp.auth.code-ttl", ""), "code-ttl must not be blank"),
                refusal("an extra public path", e -> e.setProperty("hsp.security.public-paths[1]", "/v3/api-docs/**"), "only /actuator/health"),
                refusal("a public path that only starts like health", e -> e.setProperty("hsp.security.public-paths[0]", "/actuator/health,/swagger-ui/**"), "swagger-ui"),
                refusal("forward headers framework", e -> e.setProperty("server.forward-headers-strategy", "framework"), "framework is not allowed"),
                refusal("remoteip header without native", e -> e.setProperty("server.tomcat.remoteip.remote-ip-header", "X-Forwarded-For"), "remote-ip-header is only allowed"),
                refusal("remoteip protocol header with strategy none", e -> e.setProperty("server.tomcat.remoteip.protocol-header", "X-Forwarded-Proto"), "protocol-header is only allowed"),
                // F-025 (AC-13.1, 13.2): login codes go by e-mail
                refusal("codes by SMS", e -> e.setProperty("hsp.auth.code-delivery", "sms"), "code-delivery (HSP_CODE_DELIVERY) must be email"),
                refusal("e-mail switched off", e -> e.setProperty("hsp.notification.email.enabled", "false"), "enabled (HSP_MAIL_ENABLED) must be true"),
                refusal("e-mail switch missing", e -> e.setProperty("hsp.notification.email.enabled", ""), "enabled (HSP_MAIL_ENABLED) must be true"),
                refusal("recording sender", e -> e.setProperty("hsp.notification.email.sender", "recording"), "sender must be smtp"),
                refusal("mail host missing", e -> e.setProperty("spring.mail.host", " "), "spring.mail.host (MAIL_HOST) is required"),
                refusal("mail user missing", e -> e.setProperty("spring.mail.username", ""), "spring.mail.username (MAIL_USERNAME) is required"),
                refusal("mail password missing", e -> e.setProperty("spring.mail.password", ""), "spring.mail.password (MAIL_PASSWORD) is required"),
                refusal("From address missing", e -> e.setProperty("hsp.notification.email.from-address", ""), "from-address (HSP_MAIL_FROM) must be a valid"),
                refusal("From address with a name", e -> e.setProperty("hsp.notification.email.from-address", "HSP <a@example.in>"), "from-address (HSP_MAIL_FROM) must be a valid"),
                refusal("no STARTTLS", e -> e.setProperty(SMTP + "[mail.smtp.starttls.enable]", "false"), "must be encrypted"),
                refusal("STARTTLS only when offered", e -> e.setProperty(SMTP + "[mail.smtp.starttls.required]", "false"), "must be encrypted"),
                refusal("server name not checked", e -> e.setProperty(SMTP + "[mail.smtp.ssl.checkserveridentity]", "false"), "checkserveridentity must be true"),
                refusal("login mail limit blank", e -> e.setProperty("hsp.notification.email.limits.login-per-day", ""), "limits.login-per-day must not be blank"),
                refusal("login mail limit zero", e -> e.setProperty("hsp.notification.email.limits.login-per-day", "0"), "limits.login-per-day must be between"),
                // F-007 (AC-9.8): the file store
                refusal("storage address missing", e -> e.setProperty("hsp.storage.endpoint", ""), "S3_ENDPOINT is required"),
                refusal("storage over http", e -> e.setProperty("hsp.storage.endpoint", "http://storage.example.in"), "S3_ENDPOINT must start with https://"),
                refusal("storage region missing", e -> e.setProperty("hsp.storage.region", " "), "S3_REGION is required"),
                refusal("bucket missing", e -> e.setProperty("hsp.storage.bucket", ""), "S3_BUCKET is required"),
                refusal("bucket name with a slash", e -> e.setProperty("hsp.storage.bucket", "hsp/files"), "S3_BUCKET is not a bucket name"),
                refusal("bucket name in capitals", e -> e.setProperty("hsp.storage.bucket", "HSP"), "S3_BUCKET is not a bucket name"),
                refusal("storage access key missing", e -> e.setProperty("hsp.storage.access-key", ""), "S3_ACCESS_KEY is required"),
                refusal("storage secret missing", e -> e.setProperty("hsp.storage.secret-key", ""), "S3_SECRET_KEY is required"),
                refusal("local storage access key", e -> e.setProperty("hsp.storage.access-key", "hsp_local_access"), "S3_ACCESS_KEY has the published local value"),
                refusal("local storage secret", e -> e.setProperty("hsp.storage.secret-key", "hsp_local_secret_only"), "S3_SECRET_KEY has the published local value"),
                refusal("a secret marked local_only", e -> e.setProperty("hsp.storage.secret-key", "my_local_only_secret_key"), "S3_SECRET_KEY has the published local value"),
                refusal("a secret marked local-only-", e -> e.setProperty("hsp.storage.secret-key", "local-only-secret-key-12345"), "S3_SECRET_KEY has the published local value"),
                refusal("storage secret too short", e -> e.setProperty("hsp.storage.secret-key", "fifteen-letters"), "S3_SECRET_KEY must be at least 16"),
                refusal("the server makes the bucket", e -> e.setProperty("hsp.storage.create-bucket", "true"), "create-bucket must not be true"),
                refusal("uploads abandoned too soon", e -> e.setProperty("hsp.storage.pending-ttl", "59m"), "pending-ttl must be between 1 and 22 hours"),
                refusal("uploads kept a day", e -> e.setProperty("hsp.storage.pending-ttl", "24h"), "pending-ttl must be between 1 and 22 hours"),
                refusal("no scan service", e -> e.setProperty("hsp.storage.scan.host", " "), "HSP_SCAN_HOST is required"),
                refusal("the stand-in of the scan service", e -> e.setProperty("hsp.storage.scan.mode", "stub"), "HSP_SCAN_MODE) must be clamav"),
                refusal("another way to scan", e -> e.setProperty("hsp.storage.scan.mode", "off"), "HSP_SCAN_MODE) must be clamav"),
                refusal("the port of the scan service", e -> e.setProperty("hsp.storage.scan.port", "0"), "hsp.storage.scan.port must be between 1 and 65535"),
                refusal("too many pictures at once", e -> e.setProperty("hsp.storage.image.max-concurrent", "9"), "max-concurrent must be between 1 and 8"),
                refusal("upload limit too small", e -> e.setProperty("spring.servlet.multipart.max-file-size", "4MB"), "max-file-size must be at least 5MB"),
                refusal("request limit too small", e -> e.setProperty("spring.servlet.multipart.max-request-size", "4MB"), "max-request-size must be at least 5MB"),
                refusal("local together with prod", e -> e.setActiveProfiles("prod", "local"), "cannot be combined"),
                refusal("test together with staging", e -> e.setActiveProfiles("staging", "test"), "cannot be combined"));
    }

    private static Arguments refusal(String name, Consumer<MockEnvironment> change, String expectedText) {
        return Arguments.of(name, change, expectedText);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("refusals")
    void eachBadSettingIsRefused(String name, Consumer<MockEnvironment> change, String expectedText) {
        MockEnvironment env = strict();
        change.accept(env);
        List<String> problems = StartupSettingsGuard.problems(env);
        assertThat(problems).anyMatch(p -> p.contains(expectedText));
        // the message never shows a secret value
        assertThat(String.join("|", problems)).doesNotContain(JWT).doesNotContain(HASH).doesNotContain(DATA_KEY).doesNotContain(FORMER_DATA_KEY).doesNotContain(STORAGE_SECRET).doesNotContain("hsp_local_")
                .doesNotContain(MAIL_USER).doesNotContain(MAIL_PASSWORD).doesNotContain("example.in");
    }

    /** F-025 AC-13.1: a connection that is encrypted from the first byte needs no STARTTLS. */
    @Test
    void aMailServerWithTlsFromTheStartPasses() {
        MockEnvironment env = strict();
        env.setProperty(SMTP + "[mail.smtp.starttls.enable]", "false");
        env.setProperty(SMTP + "[mail.smtp.starttls.required]", "false");
        env.setProperty(SMTP + "[mail.smtp.ssl.enable]", "true");
        assertThat(StartupSettingsGuard.problems(env)).isEmpty();
    }

    /** F-025 AC-13.5, 13.4: an operator command needs no mail server; local, test and dev do not either. Every other check stays. */
    @Test
    void anOperatorCommandAndTheRelaxedProfilesNeedNoMailServer() {
        MockEnvironment env = strict();
        for (String key : List.of("hsp.auth.code-delivery", "hsp.notification.email.enabled", "hsp.notification.email.from-address", "spring.mail.host",
                "spring.mail.username", "spring.mail.password", SMTP + "[mail.smtp.starttls.enable]")) {
            env.setProperty(key, "");
        }
        assertThat(StartupSettingsGuard.problems(env)).as("a normal start").hasSize(7);
        for (String profile : List.of("local", "test", "dev")) {
            env.setActiveProfiles(profile);
            assertThat(StartupSettingsGuard.problems(env)).as(profile).isEmpty();
        }
        env.setActiveProfiles("prod");
        env.setProperty("hsp.command", "setup");
        assertThat(StartupSettingsGuard.problems(env)).isEmpty();
        env.setProperty("hsp.auth.jwt-secret", "");
        assertThat(StartupSettingsGuard.problems(env)).hasSize(1);
    }

    @Test
    void nativeForwardingWithTheRemoteIpHeaderIsAllowedBehindAProxy() {
        MockEnvironment env = strict();
        env.setProperty("server.forward-headers-strategy", "native");
        env.setProperty("server.tomcat.remoteip.remote-ip-header", "X-Forwarded-For");
        env.setProperty("server.tomcat.remoteip.internal-proxies", "172.30.0.2");
        assertThat(StartupSettingsGuard.problems(env)).isEmpty();
        env.setProperty("server.tomcat.remoteip.trusted-proxies", ".*");
        assertThat(StartupSettingsGuard.problems(env)).singleElement().asString().contains("trusted-proxies must not be set");
        env.setProperty("server.tomcat.remoteip.trusted-proxies", "");
        env.setProperty("server.tomcat.remoteip.remote-ip-header", "");
        assertThat(StartupSettingsGuard.problems(env)).singleElement().asString().contains("remote-ip-header must be set");
    }

    @Test
    void frameworkIsRefusedInEveryProfileAndTheLimitsAreNotCheckedAgainstMaximaOutsideStrictMode() {
        MockEnvironment local = new MockEnvironment();
        local.setActiveProfiles("local");
        local.setProperty("hsp.auth.jwt-secret", "local-only-jwt-secret-0123456789abcdef-hsp");
        local.setProperty("hsp.auth.cookie-secure", "false");
        local.setProperty("hsp.auth.code-delivery", "email");
        local.setProperty("hsp.cors.allowed-origins", "http://localhost:3000");
        local.setProperty("hsp.auth.code-max-tries", "50");
        assertThat(StartupSettingsGuard.problems(local)).isEmpty();
        local.setProperty("server.forward-headers-strategy", "framework");
        assertThat(StartupSettingsGuard.problems(local)).anyMatch(p -> p.contains("framework is not allowed"));
    }

    @Test
    void devNeedsRealSecretsButAllowsTheMailCatcher() {
        MockEnvironment env = strict();
        env.setActiveProfiles("dev");
        env.setProperty("hsp.auth.code-delivery", "email");
        env.setProperty("hsp.auth.cookie-secure", "false");
        assertThat(StartupSettingsGuard.problems(env)).isEmpty();
        env.setProperty("hsp.auth.jwt-secret", "");
        assertThat(StartupSettingsGuard.problems(env)).anyMatch(p -> p.contains("jwt-secret"));
    }

    /** F-025 AC-2.1: a mail limit is a positive number, and in strict mode at most 100 times its default; no value in the message. */
    @ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"login-per-day,100000", "account-per-day,16000", "changed-per-day,4000", "other-per-day,200000", "society-floor,20000",
            "account-society-floor,2000", "changed-society-floor,500",
            "login-codes-per-address-hour,1000", "login-codes-kept-for-known,200", "proof-codes-per-address-hour,300"})
    void mailLimitsAreInRange(String key, int most) {
        String name = "hsp.notification.email.limits." + key;
        MockEnvironment env = strict();
        if (key.equals("login-codes-kept-for-known")) {
            env.setProperty("hsp.notification.email.limits.login-codes-per-address-hour", "1000"); // it must be the larger one of the two
        }
        env.setProperty(name, String.valueOf(most));
        assertThat(StartupSettingsGuard.problems(env)).isEmpty();
        for (String bad : List.of(String.valueOf(most + 1), "0", "-5", "1e2", "2.5", "many")) {
            env.setProperty(name, bad);
            assertThat(StartupSettingsGuard.problems(env)).as(bad).singleElement().asString().startsWith(name + " must be ").doesNotContain(bad.equals("0") ? "-0" : " " + bad);
        }
        env.setActiveProfiles("local");
        env.setProperty(name, String.valueOf(most + 1));
        assertThat(StartupSettingsGuard.problems(env)).as("the upper limit holds in strict mode only").isEmpty();
        env.setProperty(name, "0");
        assertThat(StartupSettingsGuard.problems(env)).as("never switched off by a zero").hasSize(1);
    }

    /** B-095: the places kept for known requests are fewer than all places, in every profile; missing settings have their defaults (10 and 2). */
    @ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"10,9,true", "10,10,false", "3,2,true", "2,,false", "3,,true", ",9,true", ",10,false", ",,true"})
    void notEveryLoginCodeOfAMailboxIsKept(String all, String kept, boolean fine) {
        MockEnvironment env = strict();
        env.setActiveProfiles("local");
        if (all != null) {
            env.setProperty("hsp.notification.email.limits.login-codes-per-address-hour", all);
        }
        if (kept != null) {
            env.setProperty("hsp.notification.email.limits.login-codes-kept-for-known", kept);
        }
        if (fine) {
            assertThat(StartupSettingsGuard.problems(env)).isEmpty();
        } else {
            assertThat(StartupSettingsGuard.problems(env)).containsExactly("hsp.notification.email.limits.login-codes-kept-for-known must be smaller than login-codes-per-address-hour");
        }
    }

    @Test
    void allProblemsComeInOneMessage() {
        MockEnvironment env = strict();
        env.setProperty("hsp.auth.jwt-secret", "x");
        env.setProperty("hsp.auth.cookie-secure", "false");
        assertThatThrownBy(() -> new StartupSettingsGuard().postProcessEnvironment(env, new SpringApplication()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least 32 bytes").hasMessageContaining("cookie-secure must be true");
    }

    /** The real application without any profile does not start; it never reaches the database. */
    @Test
    void theApplicationWithoutAProfileDoesNotStart() {
        SpringApplication app = new SpringApplication(com.hsp.HspApplication.class);
        app.setWebApplicationType(WebApplicationType.NONE);
        app.setDefaultProperties(java.util.Map.of("spring.main.banner-mode", "off"));
        assertThatThrownBy(() -> app.run("--spring.profiles.active=", "--server.port=-1",
                "--HSP_CORS_ALLOWED_ORIGINS=https://app.example"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("does not start because of its settings")
                .hasMessageContaining("hsp.auth.jwt-secret");
    }
}
