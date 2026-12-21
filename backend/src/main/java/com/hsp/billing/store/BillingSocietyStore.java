package com.hsp.billing.store;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * The only cross-society read of billing (ADR-012, design 5.6, X-9): the ids of the societies whose automatic billing is On, through the
 * narrow database function, so no billing data of any society is readable without a society bound (AC-14.3). On the list of direct SQL.
 */
@Component
public class BillingSocietyStore {

    private final JdbcClient jdbc;

    public BillingSocietyStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<UUID> societiesWithAutoBilling() {
        return jdbc.sql("select s from hsp_rls.societies_with_auto_billing() s").query(UUID.class).list();
    }

    /** F-010 (design 4.2, 8.2): the societies with automatic Dues reminders On, for {@code DuesReminderJob}. */
    public List<UUID> societiesWithAutoDuesReminders() {
        return jdbc.sql("select s from hsp_rls.societies_with_auto_dues_reminders() s").query(UUID.class).list();
    }
}
