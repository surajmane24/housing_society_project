package com.hsp.notification.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.env.MockEnvironment;

/**
 * OBS-2 (Manager ruling B4 e, T-END): the mail catcher guard of AC-19.3 refuses, in a strict start, every host that names a catcher or
 * resolves to a loopback, any-local or link-local address, whatever its spelling; a real or private relay is still allowed; local,
 * test and dev keep the catcher; the message never repeats the host.
 */
@ExtendWith(OutputCaptureExtension.class)
class NotificationChannelGuardAddressTest {

    /** IP literals and catcher names: no DNS look-up is needed for any of them. */
    private static final List<String> REFUSED = List.of("localhost.", "LOCALHOST..", " Localhost. ", "127.0.0.2", "127.255.255.254", "0.0.0.0", "::", "[::]",
            "::1", "[::1]", "0:0:0:0:0:0:0:1", "169.254.169.254", "fe80::1", "[FE80::abcd]", "::ffff:127.0.0.1", "2130706433", "mailhog", "MailHog.", "mailpit.",
            "host.docker.internal", "HOST.DOCKER.INTERNAL.", "smtp.localhost", "a.b.localhost.");

    private static InetAddress ip(String literal) {
        try {
            return InetAddress.getByName(literal);
        } catch (UnknownHostException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A fixed look-up for names (no DNS in unit tests); IP literals as Java parses them. */
    private static final Map<String, List<InetAddress>> NAMES = Map.of("catcher.internal", List.of(ip("127.0.0.1")), "twohomes.example",
            List.of(ip("203.0.113.7"), ip("::1")), "relay.corp", List.of(ip("10.0.0.5")), "smtp.provider.example", List.of(ip("203.0.113.10")), "linklocal.example",
            List.of(ip("169.254.10.10")));
    private static final Function<String, List<InetAddress>> LOOKUP = h -> NAMES.containsKey(h) ? NAMES.get(h)
            : h.matches("[0-9a-f:.%]+") ? List.of(ip(h)) : List.of();

    @Test
    void catcherNamesAndLocalAddressesAreRefusedInAStrictStart() {
        for (String host : REFUSED) {
            assertThat(NotificationChannelGuard.problems(true, host)).as(host).containsExactly(NotificationChannelGuard.PROBLEM);
        }
    }

    @Test
    void aNameThatResolvesToALocalAddressIsRefusedAlsoWhenOnlyOneOfItsAddressesIs() {
        assertThat(NotificationChannelGuard.problems(true, "catcher.internal", LOOKUP)).hasSize(1);
        assertThat(NotificationChannelGuard.problems(true, "twohomes.example", LOOKUP)).hasSize(1);
        assertThat(NotificationChannelGuard.problems(true, "linklocal.example.", LOOKUP)).hasSize(1);
    }

    @Test
    void aRealOrPrivateRelayOrAnUnknownNameIsAllowed() {
        assertThat(NotificationChannelGuard.problems(true, "smtp.provider.example", LOOKUP)).isEmpty();
        assertThat(NotificationChannelGuard.problems(true, "relay.corp", LOOKUP)).as("a private-network relay is a real server").isEmpty();
        assertThat(NotificationChannelGuard.problems(true, "10.1.2.3")).isEmpty();
        assertThat(NotificationChannelGuard.problems(true, "203.0.113.10")).isEmpty();
        assertThat(NotificationChannelGuard.problems(true, "not-resolvable.example", LOOKUP)).as("missing settings never stop the start").isEmpty();
        assertThat(NotificationChannelGuard.problems(true, ".", LOOKUP)).isEmpty();
    }

    /** F-025 AC-13.7: an unknown host name does not stop a strict start, but the operator sees an error line; the line holds no host. */
    @Test
    void anUnknownHostNameIsAnErrorLineOfAStrictStart(CapturedOutput output) {
        MockEnvironment env = new MockEnvironment().withProperty("spring.mail.host", "smtp.provider.example");
        env.setActiveProfiles("prod");
        new NotificationChannelGuard(env, LOOKUP).afterSingletonsInstantiated();
        env.setProperty("spring.mail.host", "not-resolvable.example");
        env.setActiveProfiles("local");
        new NotificationChannelGuard(env, LOOKUP).afterSingletonsInstantiated();
        assertThat(output.getAll()).doesNotContain("login codes cannot be sent");
        env.setActiveProfiles("prod");
        new NotificationChannelGuard(env, LOOKUP).afterSingletonsInstantiated();
        assertThat(output.getAll()).contains("ERROR").contains("login codes cannot be sent: mail host not found").doesNotContain("resolvable");
    }

    @Test
    void localTestAndDevKeepTheCatcher() {
        for (String host : REFUSED) {
            assertThat(NotificationChannelGuard.problems(false, host)).as(host).isEmpty();
        }
    }

    @Test
    void theMessageNeverRepeatsTheHost() {
        for (String host : REFUSED) {
            String text = String.join("\n", NotificationChannelGuard.problems(true, host));
            assertThat(text).as(host).doesNotContain(host.strip()).doesNotContain("127.").doesNotContain("169.254").doesNotContain("docker");
        }
    }

    /** The guard as Spring runs it: staging, production and no profile refuse to start; local, test and dev start; an operator command starts. */
    @Test
    void strictProfilesRefuseToStartLocalOnesStart() {
        for (String[] profiles : List.of(new String[] {"prod"}, new String[] {"staging"}, new String[] {})) {
            MockEnvironment env = new MockEnvironment().withProperty("spring.mail.host", "127.0.0.2");
            env.setActiveProfiles(profiles);
            assertThatThrownBy(() -> new NotificationChannelGuard(env).afterSingletonsInstantiated()).as(String.join(",", profiles))
                    .isInstanceOf(IllegalStateException.class).hasMessageContaining("local mail catcher").hasMessageNotContaining("127.0.0.2");
        }
        for (String profile : List.of("local", "test", "dev")) {
            MockEnvironment env = new MockEnvironment().withProperty("spring.mail.host", "localhost.");
            env.setActiveProfiles(profile);
            assertThatCode(() -> new NotificationChannelGuard(env).afterSingletonsInstantiated()).as(profile).doesNotThrowAnyException();
        }
        MockEnvironment command = new MockEnvironment().withProperty("spring.mail.host", "0.0.0.0").withProperty("hsp.command", "setup");
        command.setActiveProfiles("prod");
        assertThatCode(() -> new NotificationChannelGuard(command).afterSingletonsInstantiated()).doesNotThrowAnyException();
    }
}
