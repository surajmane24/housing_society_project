package com.hsp.billing.service;

import com.hsp.billing.service.BillingAutoRun.Outcome;
import com.hsp.billing.store.BillingSocietyStore;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.time.BusinessTime;
import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Daily at 06:00 IST and two minutes after start (design 5.6): for every society with automatic billing On, run the current month if it is due.
 * No transaction here (ADR-012 rule 2: {@code SocietyContext.runAs} must not run inside one). A society that fails never stops the next.
 * Off in tests ({@code hsp.billing.auto-run-enabled=false}); tests call {@link #runOnce()}.
 */
@Component
@EnableScheduling
public class BillingAutoRunJob {

    private static final Logger log = LoggerFactory.getLogger(BillingAutoRunJob.class);

    private final BillingSocietyStore store;
    private final BillingAutoRun autoRun;
    private final TaskScheduler scheduler;
    private final Clock clock;
    private final boolean enabled;

    public BillingAutoRunJob(BillingSocietyStore store, BillingAutoRun autoRun, TaskScheduler scheduler, Clock clock,
            @Value("${hsp.billing.auto-run-enabled:true}") boolean enabled) {
        this.store = store;
        this.autoRun = autoRun;
        this.scheduler = scheduler;
        this.clock = clock;
        this.enabled = enabled;
    }

    @Scheduled(cron = "${hsp.billing.auto-run-cron:0 0 6 * * *}", zone = "Asia/Kolkata")
    public void scheduled() {
        if (enabled) {
            runOnce();
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    public void afterStart() {
        if (enabled) {
            scheduler.schedule(this::runOnce, clock.instant().plus(Duration.ofMinutes(2)));
        }
    }

    /** The outcome per society; tests call it directly. */
    public Map<UUID, Outcome> runOnce() {
        Map<UUID, Outcome> out = new LinkedHashMap<>();
        var today = BusinessTime.today(clock);
        for (UUID id : store.societiesWithAutoBilling()) {
            try {
                out.put(id, SocietyContext.runAs(id, () -> autoRun.runFor(today)));
            } catch (RuntimeException e) {
                log.error("Automatic bill run failed for society {}: {}", id, e.getClass().getSimpleName());
                out.put(id, Outcome.ERROR);
            }
        }
        return out;
    }
}
