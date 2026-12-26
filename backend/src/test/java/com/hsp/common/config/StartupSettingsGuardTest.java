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
    private static final String STORAGE_SECRET = "a-real-storage-secret-key";
    private static final String OWNER_PASSWORD = "owner-secret-never-printed";

    private static MockEnvironment strict() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");
        env.setProperty("hsp.auth.jwt-secret", JWT);
        env.setProperty("hsp.auth.hash-key", HASH);
        env.setProperty("hsp.auth.cookie-secure", "true");
        env.setProperty("hsp.auth.code-delivery", "sms");
        // all limits as in application.yml: in strict mode a blank limit is refused
        Map.ofEntries(Map.entry("code-ttl", "5m"), Map.entry("code-max-tries", "5"), Map.entry("resend-after", "60s"),
                Map.entry("codes-per-number-hour", "5"), Map.entry("codes-per-number-day", "10"),
                Map.entry("codes-per-address-hour", "30"), Map.entry("wrong-codes-per-address-hour", "20"),
                Map.entry("wrong-codes-per-address-day", "60"), Map.entry("wrong-codes-warn-day", "100"),
                Map.entry("access-ttl", "10m"), Map.entry("reuse-window", "30s"), Map.entry("reuse-max-uses", "10"),
                Map.entry("idle-web", "7d"), Map.entry("idle-mobile", "30d"), Map.entry("session-max", "90d"),
                Map.entry("invite-ttl", "30d"))
                .forEach((k, v) -> env.setProperty("hsp.auth." + k, v));
        env.setProperty("hsp.security.public-paths[0]", "/actuator/health/**");
        env.setProperty("server.forward-headers-strategy", "none");
        env.setProperty("hsp.web-app-url", "https://app.example.in");
        env.setProperty("hsp.cors.allowed-origins", "https://app.example.in");
        // F-024: the application role and the table owner of Flyway
        env.setProperty("spring.datasource.username", "hsp_app");
        env.setProperty("spring.flyway.user", "hsp_owner");
        env.setProperty("spring.flyway.password", OWNER_PASSWORD);
        // F-007: the file store
        env.setProperty("hsp.storage.endpoint", "https://storage.example.in");
        env.setProperty("hsp.storage.region", "ap-south-1");
        env.setProperty("hsp.storage.bucket", "hsp-files");
        env.setProperty("hsp.storage.access-key", "a-real-access-key");
        env.setProperty("hsp.storage.secret-key", STORAGE_SECRET);
        env.setProperty("hsp.storage.create-bucket", "false");
        env.setProperty("hsp.storage.pending-ttl", "12h");
        env.setProperty("hsp.storage.image.max-concurrent", "2");
        env.setProperty("spring.servlet.multipart.max-file-size", "5MB");
        env.setProperty("spring.servlet.multipart.max-request-size", "6MB");
        return env;
    }

    @Test
    void goodStrictSettingsPass() {
        assertThat(StartupSettingsGuard.problems(strict())).isEmpty();
    }

    @Test
    void localAndTestNeedNoSecretsInTheEnvironment() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("local");
        env.setProperty("hsp.auth.jwt-secret", "local-only-jwt-secret-0123456789abcdef-hsp");
        env.setProperty("hsp.auth.cookie-secure", "false");
        env.setProperty("hsp.auth.code-delivery", "mail-catcher");
        env.setProperty("hsp.cors.allowed-origins", "http://localhost:3000");
        assertThat(StartupSettingsGuard.problems(env)).isEmpty();
    }

    /** F-024 AC-2.5. */
    @Test
    void ownerVariablesAreRequiredOutsideLocalAndTest() {
        for (String profile : List.of("prod", "staging", "dev")) {
            MockEnvironment env = strict();
            env.setActiveProfiles(profile);
            env.setProperty("hsp.auth.cookie-secure", "true");
            env.setProperty("hsp.auth.code-delivery", "sms");
            env.setProperty("spring.flyway.user", "");
            env.setProperty("spring.flyway.password", "");
            assertThat(StartupSettingsGuard.problems(env)).as(profile).contains("DB_OWNER_USERNAME is required", "DB_OWNER_PASSWORD is required");
        }
        MockEnvironment noProfile = strict();
        noProfile.setActiveProfiles();
        noProfile.setProperty("spring.flyway.user", "");
        assertThat(StartupSettingsGuard.problems(noProfile)).contains("DB_OWNER_USERNAME is required");
    }

    /** F-024 AC-2.5: local and test have defaults (application-local.yml, application-test.yml), nothing is required of the environment. */
    @Test
    void localAndTestHaveOwnerDefaults() {
        for (String profile : List.of("local", "test")) {
            MockEnvironment env = new MockEnvironment();
            env.setActiveProfiles(profile);
            env.setProperty("hsp.auth.jwt-secret", "local-only-jwt-secret-0123456789abcdef-hsp");
            env.setProperty("hsp.auth.cookie-secure", "false");
            env.setProperty("hsp.auth.code-delivery", "mail-catcher");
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
            env.setProperty("hsp.auth.code-delivery", "sms");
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
                        e -> e.setProperty("hsp.auth.jwt-secret", "local-only-jwt-secret-0123456789abcdef-hsp"), "published local value"),
                refusal("hash key missing", e -> e.setProperty("hsp.auth.hash-key", ""), "hash-key (HSP_AUTH_HASH_KEY) is required"),
                refusal("hash key equal to jwt secret", e -> e.setProperty("hsp.auth.hash-key", JWT), "must be different"),
                refusal("cookie not secure", e -> e.setProperty("hsp.auth.cookie-secure", "false"), "cookie-secure must be true"),
                refusal("mail catcher in strict mode", e -> e.setProperty("hsp.auth.code-delivery", "mail-catcher"), "mail-catcher is not allowed"),
                refusal("no code delivery", e -> e.setProperty("hsp.auth.code-delivery", ""), "code-delivery (HSP_CODE_DELIVERY) is required"),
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
        assertThat(String.join("|", problems)).doesNotContain(JWT).doesNotContain(HASH).doesNotContain(STORAGE_SECRET).doesNotContain("hsp_local_");
    }

    @Test
    void nativeForwardingWithTheRemoteIpHeaderIsAllowedBehindAProxy() {
        MockEnvironment env = strict();
        env.setProperty("server.forward-headers-strategy", "native");
        env.setProperty("server.tomcat.remoteip.remote-ip-header", "X-Forwarded-For");
        assertThat(StartupSettingsGuard.problems(env)).isEmpty();
    }

    @Test
    void frameworkIsRefusedInEveryProfileAndTheLimitsAreNotCheckedAgainstMaximaOutsideStrictMode() {
        MockEnvironment local = new MockEnvironment();
        local.setActiveProfiles("local");
        local.setProperty("hsp.auth.jwt-secret", "local-only-jwt-secret-0123456789abcdef-hsp");
        local.setProperty("hsp.auth.cookie-secure", "false");
        local.setProperty("hsp.auth.code-delivery", "mail-catcher");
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
        env.setProperty("hsp.auth.code-delivery", "mail-catcher");
        env.setProperty("hsp.auth.cookie-secure", "false");
        assertThat(StartupSettingsGuard.problems(env)).isEmpty();
        env.setProperty("hsp.auth.jwt-secret", "");
        assertThat(StartupSettingsGuard.problems(env)).anyMatch(p -> p.contains("jwt-secret"));
    }

    /** F-025 AC-2.1: a mail limit is a positive number, and in strict mode at most 100 times its default; no value in the message. */
    @ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"login-per-day,100000", "account-per-day,20000", "other-per-day,200000", "society-floor,20000",
            "login-codes-per-address-hour,1000", "proof-codes-per-address-hour,300"})
    void mailLimitsAreInRange(String key, int most) {
        String name = "hsp.notification.email.limits." + key;
        MockEnvironment env = strict();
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
