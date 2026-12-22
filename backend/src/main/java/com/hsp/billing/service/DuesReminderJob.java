package com.hsp.billing.service;

import com.hsp.billing.store.BillingSocietyStore;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.time.BusinessTime;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * F-010 D-12, design 8.2 (US-16): daily at 10:00 IST ({@code hsp.billing.dues-reminder-cron}) for every society with automatic Dues
 * reminders On, the overdue and due-soon reminders of the day. Not after start (a restart never sends twice: the keys hold anyway). The
 * {@code BillingAutoRunJob} pattern: no transaction here ({@code runAs} must not run inside one), one failing society never stops the
 * next (AC-16.5). Off in tests ({@code hsp.billing.dues-reminder-enabled=false}); tests call {@link #runOnce()}.
 */
@Component
@EnableScheduling
public class DuesReminderJob {

    private static final Logger log = LoggerFactory.getLogger(DuesReminderJob.class);

    /** The default schedule (AC-10.5): 10:00 every day, India time. */
    public static final String DEFAULT_CRON = "0 0 10 * * *";

    private final BillingSocietyStore store;
    private final DuesReminderService reminders;
    private final Clock clock;
    private final boolean enabled;

    public DuesReminderJob(BillingSocietyStore store, DuesReminderService reminders, Clock clock,
            @Value("${hsp.billing.dues-reminder-enabled:true}") boolean enabled) {
        this.store = store;
        this.reminders = reminders;
        this.clock = clock;
        this.enabled = enabled;
    }

    @Scheduled(cron = "${hsp.billing.dues-reminder-cron:" + DEFAULT_CRON + "}", zone = "Asia/Kolkata")
    public void scheduled() {
        if (enabled) {
            runOnce();
        }
    }

    /** New requests per society (-1 = that society failed); tests call it directly. */
    public Map<UUID, Integer> runOnce() {
        Map<UUID, Integer> out = new LinkedHashMap<>();
        LocalDate today = BusinessTime.today(clock);
        for (UUID id : store.societiesWithAutoDuesReminders()) {
            try {
                out.put(id, SocietyContext.runAs(id, () -> reminders.remindAutomatically(today)));
            } catch (RuntimeException e) {
                log.error("Automatic dues reminders failed for society {}: {}", id, e.getClass().getSimpleName());
                out.put(id, -1);
            }
        }
        return out;
    }
}
