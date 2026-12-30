package com.hsp.notification.service;

import com.hsp.common.tenancy.SocietyContext;
import com.hsp.notification.config.NotificationProperties;
import com.hsp.notification.delivery.DeliveryWorker;
import com.hsp.notification.store.NotificationStore;
import jakarta.annotation.PreDestroy;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Design 5.3 (D-2): one loop per server. It looks for work every 5 s and at once when a transaction with new requests commits
 * ({@link NotificationsRequested}, after commit only: a rolled-back request wakes nobody). Each round lists the societies with work
 * (narrow function) and runs processing and sending per society with {@code SocietyContext.runAs}, outside a transaction (ADR-012
 * rule 2). A society that fails is logged with its id and never stops the next. Two servers may run it at the same time: the claims
 * use {@code SKIP LOCKED} (AC-8.5). Off in tests ({@code hsp.notification.worker-enabled=false}); tests call {@link #runOnce()} or
 * {@link #runFor()}.
 */
@Component
public class NotificationWorker {

    private static final Logger log = LoggerFactory.getLogger(NotificationWorker.class);
    private static final int MAX_ROUNDS = 10;

    private final NotificationStore store;
    private final NotificationProcessor processor;
    private final DeliveryWorker deliveries;
    private final NotificationProperties properties;
    private final Semaphore wake = new Semaphore(0);
    private volatile Thread loop;
    private volatile boolean running;
    private volatile boolean stopping;

    public NotificationWorker(NotificationStore store, NotificationProcessor processor, DeliveryWorker deliveries, NotificationProperties properties) {
        this.store = store;
        this.processor = processor;
        this.deliveries = deliveries;
        this.properties = properties;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        if (!properties.workerEnabled() || loop != null || stopping) {
            return;
        }
        running = true;
        Thread t = new Thread(this::loop, "notification-worker");
        t.setDaemon(true);
        loop = t;
        t.start();
    }

    /** After the commit of a transaction that wrote requests: look for work now instead of at the next poll. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onRequested(NotificationsRequested event) {
        wake();
    }

    public void wake() {
        wake.release();
    }

    private void loop() {
        while (running) {
            try {
                wake.tryAcquire(properties.pollInterval().toMillis(), TimeUnit.MILLISECONDS);
                wake.drainPermits();
                runOnce();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (RuntimeException e) {
                log.error("Notification worker round failed: {}", e.getClass().getSimpleName());
            }
        }
    }

    /** Rounds over every society with work until none is left (at most 10 rounds); the number of requests and Deliveries handled. */
    public int runOnce() {
        int total = 0;
        for (int round = 0; round < MAX_ROUNDS; round++) {
            int work = 0;
            for (UUID society : store.societiesWithWork()) {
                if (stopping) {
                    return total + work;
                }
                try {
                    work += SocietyContext.runAs(society, this::runFor);
                } catch (RuntimeException e) {
                    log.error("Notifications of society {} failed: {}", society, e.getClass().getSimpleName());
                }
            }
            total += work;
            if (work == 0) {
                break;
            }
        }
        return total;
    }

    /** One round for the society of this thread (tests call it with a moved clock). */
    public int runFor() {
        return processor.processDue() + deliveries.sendDue();
    }

    /** B-115, first step of a stop: the loop ends after what it is doing now. It is not interrupted, because it may be writing the result of a send. */
    public void stopTaking() {
        stopping = true;
        running = false;
        wake();
    }

    /** Second step: waits for the end of the loop, at most until {@code deadline} ({@link System#nanoTime}); false when it still runs. */
    public boolean awaitEnd(long deadline) throws InterruptedException {
        Thread t = loop;
        long left = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
        if (t != null && left > 0) {
            t.join(left);
        }
        return t == null || !t.isAlive();
    }

    /** Last step, also the only one when a bean is destroyed without an ordered stop. */
    @PreDestroy
    public void end() {
        stopTaking();
        Thread t = loop;
        if (t != null) {
            t.interrupt();
        }
    }
}
