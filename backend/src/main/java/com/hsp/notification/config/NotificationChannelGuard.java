package com.hsp.notification.config;

import com.hsp.common.config.StartupSettingsGuard;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * AC-19.3: a staging or production server whose mail server is a local mail catcher does
 * not start, so no real person's e-mail ever lands in a catcher. OBS-2 (Manager ruling B4 e, T-END): besides the catcher names
 * ({@code mailpit}, {@code mailhog}, {@code localhost} and any {@code *.localhost}, {@code host.docker.internal}, with or without a
 * trailing dot, in any case, IPv6 in brackets) any host that resolves to a loopback ({@code 127.0.0.0/8}, {@code ::1}), any-local
 * ({@code 0.0.0.0}, {@code ::}) or link-local ({@code 169.254.0.0/16}, {@code fe80::/10}) address is refused, the same way Java will
 * connect to it. A name that does not resolve at start is not refused, but it is an error line: login codes go by e-mail
 * (F-025 AC-13.7). The message never repeats the host. The recording push sender of slice C is refused by {@code PushChannelGuard}.
 */
@Component
public class NotificationChannelGuard implements SmartInitializingSingleton {

    /** Catcher host names (lower case, no trailing dot), refused by name before any address is looked up. */
    static final Set<String> CATCHER_NAMES = Set.of("localhost", "mailpit", "mailhog", "host.docker.internal");

    static final String PROBLEM = "The mail server is a local mail catcher or a local address (not allowed outside local, test and dev; set MAIL_HOST)";

    static final String HOST_NOT_FOUND = "login codes cannot be sent: mail host not found";

    private static final Logger log = LoggerFactory.getLogger(NotificationChannelGuard.class);

    private final Environment environment;
    private final Function<String, List<InetAddress>> resolver;

    @Autowired
    public NotificationChannelGuard(Environment environment) {
        this(environment, NotificationChannelGuard::resolve);
    }

    /** Unit tests give the address look-up. */
    NotificationChannelGuard(Environment environment, Function<String, List<InetAddress>> resolver) {
        this.environment = environment;
        this.resolver = resolver;
    }

    @Override
    public void afterSingletonsInstantiated() {
        if (environment.containsProperty("hsp.command")) {
            return; // an operator command (set-up) sends nothing
        }
        boolean strict = StartupSettingsGuard.isStrict(environment);
        String host = environment.getProperty("spring.mail.host");
        List<String> problems = problems(strict, host, resolver);
        if (!problems.isEmpty()) {
            throw new IllegalStateException("The server does not start because of its settings:\n - " + String.join("\n - ", problems));
        }
        if (strict && host != null && !host.isBlank() && resolver.apply(normalise(host)).isEmpty()) {
            log.error(HOST_NOT_FOUND);
        }
    }

    /** The problems of a strict (staging, production, no profile) start; the host is not part of the text. */
    public static List<String> problems(boolean strict, String mailHost) {
        return problems(strict, mailHost, NotificationChannelGuard::resolve);
    }

    /** Same, with the address look-up given (unit tests use a fixed one for names; IP literals are never looked up in DNS). */
    static List<String> problems(boolean strict, String mailHost, Function<String, List<InetAddress>> resolver) {
        if (!strict || mailHost == null || mailHost.isBlank()) {
            return List.of();
        }
        String host = normalise(mailHost);
        if (host.isEmpty()) {
            return List.of();
        }
        if (CATCHER_NAMES.contains(host) || host.endsWith(".localhost") || resolver.apply(host).stream().anyMatch(NotificationChannelGuard::isLocal)) {
            return List.of(PROBLEM);
        }
        return List.of();
    }

    /** Lower case, no spaces, no IPv6 brackets, no trailing dots ({@code localhost.} is {@code localhost}). */
    static String normalise(String mailHost) {
        String h = mailHost.strip().toLowerCase(Locale.ROOT);
        if (h.startsWith("[") && h.endsWith("]")) {
            h = h.substring(1, h.length() - 1);
        }
        while (h.endsWith(".")) {
            h = h.substring(0, h.length() - 1);
        }
        return h;
    }

    static boolean isLocal(InetAddress a) {
        return a.isLoopbackAddress() || a.isAnyLocalAddress() || a.isLinkLocalAddress();
    }

    private static List<InetAddress> resolve(String host) {
        try {
            return Arrays.asList(InetAddress.getAllByName(host));
        } catch (UnknownHostException | SecurityException e) {
            return List.of();
        }
    }
}
