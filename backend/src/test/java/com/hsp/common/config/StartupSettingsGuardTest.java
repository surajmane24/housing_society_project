package com.hsp.common.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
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

    private static MockEnvironment strict() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");
        env.setProperty("hsp.auth.jwt-secret", JWT);
        env.setProperty("hsp.auth.hash-key", HASH);
        env.setProperty("hsp.auth.cookie-secure", "true");
        env.setProperty("hsp.auth.code-delivery", "sms");
        env.setProperty("hsp.auth.access-ttl", "10m");
        env.setProperty("hsp.auth.code-max-tries", "5");
        env.setProperty("hsp.web-app-url", "https://app.example.in");
        env.setProperty("hsp.cors.allowed-origins", "https://app.example.in");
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
        assertThat(String.join("|", problems)).doesNotContain(JWT).doesNotContain(HASH);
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
