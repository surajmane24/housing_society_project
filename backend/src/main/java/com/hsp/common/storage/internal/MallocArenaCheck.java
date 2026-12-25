package com.hsp.common.storage.internal;

import com.hsp.common.config.StartupSettingsGuard;
import java.util.Locale;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Tells the operator of a strict profile when {@code MALLOC_ARENA_MAX} is not set for the server process (B-061, F-008/SEC-G1-1). The
 * C library of Linux keeps freed memory for each group of threads, and every upload is worked on by another thread. The memory figure of the
 * README was measured with this limit (ADR-017, amendment A). It is an environment variable of the process, read before Java starts, so no
 * setting of the application can replace it. A warning only: the server works, with a figure that nobody has proved.
 */
@Component
public class MallocArenaCheck {

    static final String VARIABLE = "MALLOC_ARENA_MAX";
    static final int MOST = 2;
    private static final Logger log = LoggerFactory.getLogger(MallocArenaCheck.class);

    private final Environment environment;

    public MallocArenaCheck(Environment environment) {
        this.environment = environment;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        if (environment.getProperty("hsp.command") == null) {
            // the variable of the process itself, not a Spring property of the same name
            warning(StartupSettingsGuard.isStrict(environment), System.getProperty("os.name"), System.getenv(VARIABLE)).ifPresent(log::warn);
        }
    }

    /** The one line for the log; the value is not repeated. 0 and anything that is not a number mean "no limit" for the C library. */
    static Optional<String> warning(boolean strict, String os, String value) {
        if (!strict || os == null || !os.toLowerCase(Locale.ROOT).startsWith("linux") || isLimited(value)) {
            return Optional.empty();
        }
        return Optional.of("Memory: the environment variable " + VARIABLE + " is missing or above " + MOST + "; while many pictures are "
                + "uploaded the server can need more memory than the README says. Set " + VARIABLE + "=" + MOST + ", see README, \"File storage\"");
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
