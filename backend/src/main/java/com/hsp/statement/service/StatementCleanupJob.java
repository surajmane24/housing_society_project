package com.hsp.statement.service;

import com.hsp.statement.store.StatementStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Daily at 04:15 IST (F-012.1 D-14): one call of the retention function for all societies. The texts of the bank go 12 months after the upload, a remembered payer 24 months after his
 * last payment or with his flat; the ages are fixed in the function. Safe to run twice and on two servers. Off in tests ({@code hsp.statements.cleanup-enabled=false}); tests call
 * {@link #run()}.
 */
@Component
@EnableScheduling
public class StatementCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(StatementCleanupJob.class);

    private final StatementStore store;
    private final boolean enabled;

    public StatementCleanupJob(StatementStore store, @Value("${hsp.statements.cleanup-enabled:true}") boolean enabled) {
        this.store = store;
        this.enabled = enabled;
    }

    @Scheduled(cron = "0 15 4 * * *", zone = "Asia/Kolkata")
    public void scheduled() {
        if (enabled) {
            run();
        }
    }

    /** The number of changed rows. */
    public int run() {
        int changed = store.purge();
        log.info("Statement clean-up changed {} rows", changed);
        return changed;
    }
}
