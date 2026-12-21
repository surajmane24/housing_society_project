package com.hsp.notification.service;

import com.hsp.notification.store.NotificationStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Daily at 03:45 IST (design 8.2, BR-16): one call of the retention function for all societies. Inbox items go after 12 months,
 * requests with their Notifications, Deliveries and attempts after 90 days (AC-4.10, AC-13.5, AC-18.4); the ages are fixed in the
 * function. Safe to run twice and on two servers. Off in tests ({@code hsp.notification.cleanup-enabled=false}); tests call {@link #run()}.
 */
@Component
@EnableScheduling
public class NotificationCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(NotificationCleanupJob.class);

    private final NotificationStore store;
    private final boolean enabled;

    public NotificationCleanupJob(NotificationStore store, @Value("${hsp.notification.cleanup-enabled:true}") boolean enabled) {
        this.store = store;
        this.enabled = enabled;
    }

    @Scheduled(cron = "0 45 3 * * *", zone = "Asia/Kolkata")
    public void scheduled() {
        if (enabled) {
            run();
        }
    }

    /** The number of rows removed. */
    public int run() {
        int removed = store.purgeOld();
        log.info("Notification clean-up removed {} rows", removed);
        return removed;
    }
}
