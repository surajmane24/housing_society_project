package com.hsp.notification.store;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * The direct SQL of the notification service (ADR-007 amendment 2026-12-21, design 5.1): the request insert with
 * {@code ON CONFLICT DO NOTHING}, the claims with {@code FOR UPDATE SKIP LOCKED}, and the two narrow cross-society functions
 * (ADR-012 rules 2 and 3), each with one caller (GuardRails {@code NARROW_PATH_CALLERS}). On the list of direct SQL.
 */
@Component
public class NotificationStore {

    private final JdbcClient jdbc;

    public NotificationStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Ids of the societies with a request or a Delivery due now (no other data). Only caller: {@code NotificationWorker}. */
    public List<UUID> societiesWithWork() {
        return jdbc.sql("select s from hsp_rls.societies_with_notification_work() s").query(UUID.class).list();
    }

    /** Retention for all societies, ages fixed in the function (BR-16); the number of rows removed. Only caller: {@code NotificationCleanupJob}. */
    public int purgeOld() {
        Integer n = jdbc.sql("select hsp_rls.purge_old_notifications()").query(Integer.class).single();
        return n == null ? 0 : n;
    }
}
