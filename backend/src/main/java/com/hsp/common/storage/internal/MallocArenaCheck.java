package com.hsp.common.storage.internal;

import com.hsp.common.config.StartupSettingsGuard;
import java.util.Locale;
import java.util.Optional;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * A server with a strict profile on Linux does not start without {@code MALLOC_ARENA_MAX} of 1 or 2 (B-066, ADR-017 amendment D). The
 * C library of Linux keeps freed memory for each group of threads, and every upload is worked on by another thread: without the limit the
 * server was stopped (out of memory) after 40 seconds of uploads. The memory figure of the README was measured with it. It is an environment
 * variable of the process, read before Java starts, so no setting of the application can replace it. The operator commands store no file and
 * always start.
 */
@Component
public class MallocArenaCheck implements InitializingBean {

    static final String VARIABLE = "MALLOC_ARENA_MAX";
    static final int MOST = 2;

    private final Environment environment;
    private final String os;
    private final String value;

    /** The variable of the process itself, not a Spring property of the same name. */
    @Autowired
    public MallocArenaCheck(Environment environment) {
        this(environment, System.getProperty("os.name"), System.getenv(VARIABLE));
    }

    /** For tests: another system. */
    MallocArenaCheck(Environment environment, String os, String value) {
        this.environment = environment;
        this.os = os;
        this.value = value;
    }

    /** While the application is built up, so before the first request is answered. */
    @Override
    public void afterPropertiesSet() {
        problem(StartupSettingsGuard.isStrict(environment), os, value, environment.getProperty("hsp.command") != null).ifPresent(p -> {
            throw new IllegalStateException(p);
        });
    }

    /** Why the server must not start; the value is not repeated. 0 and anything that is not a number mean "no limit" for the C library. */
    static Optional<String> problem(boolean strict, String os, String value, boolean operatorCommand) {
        if (!strict || operatorCommand || os == null || !os.toLowerCase(Locale.ROOT).startsWith("linux") || isLimited(value)) {
            return Optional.empty();
        }
        return Optional.of("The server does not start: the environment variable " + VARIABLE + " must be 1 or " + MOST + " (recommended " + MOST
                + "). See README, \"File storage\".");
    }

    private static boolean isLimited(String value) {
        try {
            int arenas = value == null ? 0 : Integer.parseInt(value.trim());
            return arenas >= 1 && arenas <= MOST;
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
