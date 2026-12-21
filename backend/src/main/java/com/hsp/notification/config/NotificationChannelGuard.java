package com.hsp.notification.config;

import com.hsp.common.config.StartupSettingsGuard;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * AC-19.3 (same pattern as {@code LoginCodeSenderGuard}): a staging or production server whose mail server is the local mail catcher
 * does not start, so no real person's e-mail ever lands in a catcher. Pure function of the settings, so each refusal is a unit test.
 * The recording push sender of slice C is refused by the same guard.
 */
@Component
public class NotificationChannelGuard implements SmartInitializingSingleton {

    static final Set<String> CATCHER_HOSTS = Set.of("localhost", "127.0.0.1", "::1", "[::1]", "mailpit");

    private final Environment environment;

    public NotificationChannelGuard(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void afterSingletonsInstantiated() {
        if (environment.containsProperty("hsp.command")) {
            return; // an operator command (set-up) sends nothing
        }
        List<String> problems = problems(StartupSettingsGuard.isStrict(environment), environment.getProperty("spring.mail.host"));
        if (!problems.isEmpty()) {
            throw new IllegalStateException("The server does not start because of its settings:\n - " + String.join("\n - ", problems));
        }
    }

    /** The problems of a strict (staging, production, no profile) start; the host is not part of the text. */
    public static List<String> problems(boolean strict, String mailHost) {
        if (strict && mailHost != null && CATCHER_HOSTS.contains(mailHost.strip().toLowerCase(Locale.ROOT))) {
            return List.of("The mail server is the local mail catcher (not allowed outside local, test and dev; set MAIL_HOST)");
        }
        return List.of();
    }
}
