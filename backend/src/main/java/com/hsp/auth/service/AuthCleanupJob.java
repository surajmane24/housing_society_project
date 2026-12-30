package com.hsp.auth.service;

import com.hsp.auth.store.KnownDeviceStore;
import com.hsp.auth.store.LoginCodeStore;
import com.hsp.auth.store.OperatorPassStore;
import com.hsp.auth.store.SessionStore;
import com.hsp.common.limit.ActionTries;
import com.hsp.common.ops.OperatorWarningStore;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Daily clean-up at 03:30 IST (design 8): login codes, wrong-code records and counted actions older than 48 hours and sessions that ended or expired more than
 * 30 days ago (their renewal tokens go with them); devices nobody logged in on for 90 days; passes of the operator that ended 24 hours ago; warnings to the operator that ended 30 days ago. Safe to run twice, so no ShedLock yet. Off in tests
 * ({@code hsp.auth.cleanup-enabled=false}).
 */
@Component
@EnableScheduling
@ConditionalOnProperty(name = "hsp.auth.cleanup-enabled", havingValue = "true", matchIfMissing = true)
public class AuthCleanupJob {

    static final Duration CODE_RETENTION = Duration.ofHours(48);
    static final Duration SESSION_RETENTION = Duration.ofDays(30);
    private static final Logger log = LoggerFactory.getLogger(AuthCleanupJob.class);

    private final LoginCodeStore codes;
    private final SessionStore sessions;
    private final ActionTries actions;
    private final KnownDeviceStore devices;
    private final OperatorPassStore passes;
    private final OperatorWarningStore warnings;
    private final Clock clock;

    public AuthCleanupJob(LoginCodeStore codes, SessionStore sessions, ActionTries actions, KnownDeviceStore devices, OperatorPassStore passes, OperatorWarningStore warnings, Clock clock) {
        this.codes = codes;
        this.sessions = sessions;
        this.actions = actions;
        this.devices = devices;
        this.passes = passes;
        this.warnings = warnings;
        this.clock = clock;
    }

    @Scheduled(cron = "0 30 3 * * *", zone = "Asia/Kolkata")
    public void scheduled() {
        run();
    }

    /** Returns the number of deleted codes and sessions. */
    public int run() {
        Instant now = clock.instant();
        int deletedCodes = codes.deleteCreatedBefore(now.minus(CODE_RETENTION)) + codes.deleteFailuresBefore(now.minus(CODE_RETENTION));
        int deletedActions = actions.purge();
        int deletedDevices = devices.purge();
        passes.purge();
        warnings.purge();
        int deletedSessions = sessions.deleteFinishedBefore(now.minus(SESSION_RETENTION));
        log.info("Clean-up removed {} login codes, {} counted actions, {} known devices and {} sessions", deletedCodes, deletedActions, deletedDevices, deletedSessions);
        return deletedCodes + deletedSessions;
    }
}
