package com.hsp.notification.delivery;

import com.hsp.common.audit.AuditLog;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.ChannelSender.OutgoingMessage;
import com.hsp.notification.api.ChannelSender.SendResult;
import com.hsp.notification.api.ChannelSender;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.api.MailClass;
import com.hsp.notification.api.NotificationTypeDefinition;
import com.hsp.notification.api.Value;
import com.hsp.notification.config.NotificationProperties;
import com.hsp.notification.entity.AttemptResult;
import com.hsp.notification.entity.Notification;
import com.hsp.notification.repository.NotificationRepository;
import com.hsp.notification.store.NotificationStore.ClaimedDelivery;
import com.hsp.notification.store.NotificationStore.Finish;
import com.hsp.notification.store.NotificationStore;
import com.hsp.notification.template.TemplateException;
import com.hsp.notification.template.TemplateRenderer.Rendered;
import com.hsp.notification.template.TemplateRenderer;
import jakarta.annotation.PreDestroy;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Design 5.11 "transient Values": sends a message whose text holds a secret (the e-mail code) that is <b>never stored</b> (trap 8). In
 * {@code requestNow}'s transaction the Deliveries were stored with the masked text and are claimed here at once (lease, one open
 * attempt), so the worker can never pick one up and send the masked text. After the commit this class renders the real text from the
 * Values that exist only in memory, sends it on its own thread (attempts after 0 s, 5 s and 20 s, all inside the 2-minute lease, R-2)
 * and records the result. A temporary failure after the last attempt is {@code FAILED}: it is never queued again, because the worker
 * would send the masked text; the person asks for a new code. When the server stops first, the lease runs out and the interruption rule
 * of {@link DeliveryWorker} marks the Delivery {@code FAILED INTERRUPTED} (it is never sent again).
 *
 * <p>B-112: the message to the mailbox a person had ({@link MailClass#CHANGED}) holds no secret and must not be lost, so nothing of it is in memory only:
 * its address is stored with the change ({@code held_mail}) and {@link DeliveryWorker} sends it, at once from a thread of this class or in any later round.
 *
 * <p>B-046: this server keeps at most {@code hsp.notification.dispatch-queue} sends, waiting and running together. The place is taken inside
 * the transaction: when none is left the caller gets {@code NOTIFICATIONS_BUSY} at once and nothing is stored. Login codes do not come
 * here; they have their own queues ({@code LoginCodeDispatcher}).
 */
@Component
public class NotificationDispatcher {

    private static final Logger log = LoggerFactory.getLogger(NotificationDispatcher.class);
    private static final int THREADS = 4;
    /** Told to a person who found no place. */
    private static final int BUSY_RETRY_SECONDS = 60;

    private final NotificationStore store;
    private final NotificationRepository notifications;
    private final ChannelSenders senders;
    private final TemplateRenderer renderer;
    private final DeliveryWorker worker;
    private final NotificationProperties properties;
    private final Clock clock;
    private final boolean async;
    private final long[] retryDelaysMillis;
    private final Semaphore places;
    private final CountDownLatch stopping = new CountDownLatch(1);
    private final ThreadPoolExecutor executor = new ThreadPoolExecutor(THREADS, THREADS, 0, TimeUnit.MILLISECONDS, new LinkedBlockingQueue<>(), r -> {
        Thread t = new Thread(r, "notification-dispatcher");
        t.setDaemon(true);
        return t;
    });

    @Autowired
    public NotificationDispatcher(NotificationStore store, NotificationRepository notifications, ChannelSenders senders, TemplateRenderer renderer,
            DeliveryWorker worker, NotificationProperties properties, Clock clock, @org.springframework.beans.factory.annotation.Value("${hsp.notification.async:true}") boolean async,
            @org.springframework.beans.factory.annotation.Value("${hsp.notification.dispatch-retry-millis:0,5000,20000}") long[] retryDelaysMillis,
            @org.springframework.beans.factory.annotation.Value("${hsp.notification.dispatch-queue:200}") int queue) {
        this.places = new Semaphore(Math.max(1, queue));
        this.store = store;
        this.notifications = notifications;
        this.senders = senders;
        this.renderer = renderer;
        this.worker = worker;
        this.properties = properties;
        this.clock = clock;
        this.async = async;
        this.retryDelaysMillis = retryDelaysMillis.length == 0 ? new long[] {0} : retryDelaysMillis.clone();
    }

    /**
     * Inside the transaction of {@code requestNow}, after the expansion has been flushed: claims the Deliveries of the request and, when
     * the transaction commits, sends them. After a rollback nothing was stored and nothing is sent (BR-2). The Values stay in memory only.
     * {@code to} is the address of a type with {@code addressFromRequest} (F-025 design 5.7), else null; it stays in memory only, too.
     * With {@code unnamed} the texts name no person (B-097). A message to a former mailbox is stored completely and sent by the worker (B-112),
     * at once or, when its place is one of a later day, not before {@code sendAfter} (B-113; null: at once). Other types do not wait.
     */
    public void sendAfterCommit(UUID requestId, NotificationTypeDefinition type, Map<String, Value> values, EmailAddress to, boolean unnamed, Instant sendAfter) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("The dispatcher is called inside the transaction of requestNow");
        }
        if (type.mailClass() == MailClass.CHANGED) {
            storeAndSendAfterCommit(requestId, type, to, sendAfter);
            return;
        }
        String actor = AuditLog.currentActor();
        Instant now = clock.instant();
        Instant leaseUntil = now.plus(properties.lease()).truncatedTo(ChronoUnit.MICROS);
        Map<UUID, String> languageOf = new HashMap<>();
        List<ClaimedDelivery> claimed = new java.util.ArrayList<>();
        for (Notification n : notifications.findByRequestId(requestId)) {
            languageOf.put(n.getId(), n.getLanguage());
            claimed.addAll(store.claimDeliveriesOf(n.getId(), now, leaseUntil, actor));
        }
        if (claimed.isEmpty()) {
            return;
        }
        Map<String, Value> secret = Map.copyOf(values);
        runAfterCommit(type.code(), () -> sendAll(type, secret, to, unnamed, claimed, languageOf, leaseUntil, actor));
    }

    /** B-112: the stored text and the stored address are the whole message, so the server may stop at any moment before the send: the next round finds it. */
    private void storeAndSendAfterCommit(UUID requestId, NotificationTypeDefinition type, EmailAddress to, Instant sendAfter) {
        String actor = AuditLog.currentActor();
        Instant now = clock.instant();
        boolean later = sendAfter != null && sendAfter.isAfter(now);
        List<UUID> waiting = notifications.findByRequestId(requestId).stream().map(Notification::getId)
                .filter(id -> store.keepAddress(id, to.value(), later ? sendAfter : now, now, actor) > 0).toList();
        if (!waiting.isEmpty() && !later) {
            runAfterCommit(type.code(), () -> waiting.forEach(id -> worker.sendIfDue(id, actor)));
        }
    }

    /**
     * Runs {@code send} on a thread of the dispatcher, in the society of the caller, after the transaction of the caller commits; never after
     * a rollback. Takes one place of the queue now.
     *
     * @param what the Notification type, for the log
     * @throws HspException {@code NOTIFICATIONS_BUSY} when every place is taken; the caller lets it through, so its transaction rolls back
     */
    public void runAfterCommit(String what, Runnable send) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("The dispatcher is called inside the transaction that stores what it sends");
        }
        UUID society = SocietyContext.require();
        if (!places.tryAcquire()) {
            throw new HspException(ErrorCode.NOTIFICATIONS_BUSY, "All places of the message queue are taken").with("retryAfterSeconds", BUSY_RETRY_SECONDS);
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            private boolean handedOver;

            @Override
            public void afterCommit() {
                Future<?> done = executor.submit(() -> {
                    try {
                        SocietyContext.runAs(society, send);
                    } catch (RuntimeException e) {
                        log.error("The dispatcher of {} failed: {}", what, e.getClass().getSimpleName());
                    } finally {
                        places.release();
                    }
                });
                handedOver = true;
                if (!async) {
                    try {
                        done.get(2, TimeUnit.MINUTES);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } catch (ExecutionException | TimeoutException e) {
                        log.error("The dispatcher of {} failed: {}", what, e.getClass().getSimpleName());
                    }
                }
            }

            /** After a rollback, and when the send could not be handed over (the server stops): the place is free again. */
            @Override
            public void afterCompletion(int status) {
                if (!handedOver) {
                    places.release();
                }
            }
        });
    }

    private void sendAll(NotificationTypeDefinition type, Map<String, Value> values, EmailAddress to, boolean unnamed, List<ClaimedDelivery> claimed, Map<UUID, String> languageOf,
            Instant leaseUntil, String actor) {
        UUID society = SocietyContext.require();
        // SEC-7 (T-END): the same link rule as the worker; no query unless a Delivery is of a relation-bound Category with a flat
        LinkChecks.Round links = worker.linkRound(claimed);
        SourceChecks.Round sources = worker.sourceRound(claimed);
        for (ClaimedDelivery c : claimed) {
            try {
                if (links.noLongerLinked(c)) {
                    worker.finish(c, leaseUntil, AttemptResult.NOT_SENT, DeliveryReason.NO_LONGER_LINKED, Finish.SKIPPED, null, actor);
                    continue;
                }
                SourceChecks.Answer source = sources.of(c);
                if (source == SourceChecks.Answer.CLOSED) {
                    worker.finish(c, leaseUntil, AttemptResult.NOT_SENT, DeliveryReason.SOURCE_CLOSED, Finish.SKIPPED, null, actor);
                    continue;
                }
                if (source == SourceChecks.Answer.UNKNOWN) {
                    // not Queued: the worker would send the masked text
                    worker.finish(c, leaseUntil, AttemptResult.NOT_SENT, DeliveryReason.PROVIDER_ERROR, Finish.FAILED, null, actor);
                    continue;
                }
                sendOne(society, type, values, to, unnamed, c, languageOf.getOrDefault(c.notificationId(), "en"), leaseUntil, actor);
            } catch (RuntimeException e) {
                // a Delivery that was claimed is always finished: the lease would otherwise end it as INTERRUPTED later
                log.error("Delivery {} ({} {}): the dispatcher failed: {}", c.id(), c.channel(), c.type(), e.getClass().getSimpleName());
                worker.finish(c, leaseUntil, AttemptResult.PERMANENT_FAILURE, DeliveryReason.PROVIDER_ERROR, Finish.FAILED, null, actor);
            }
        }
    }

    private void sendOne(UUID society, NotificationTypeDefinition type, Map<String, Value> values, EmailAddress to, boolean unnamed, ClaimedDelivery c, String language, Instant leaseUntil,
            String actor) {
        Optional<ChannelSender> sender = senders.of(c.channel());
        if (sender.isEmpty()) {
            worker.finish(c, leaseUntil, AttemptResult.NOT_SENT, DeliveryReason.NOT_SET_UP, Finish.SKIPPED, null, actor);
            return;
        }
        Rendered text;
        try {
            text = renderer.render(type, language, values, unnamed);
        } catch (TemplateException e) {
            log.error("Delivery {} ({} {}): the text could not be made", c.id(), c.channel(), c.type());
            worker.finish(c, leaseUntil, AttemptResult.PERMANENT_FAILURE, DeliveryReason.PROVIDER_ERROR, Finish.FAILED, null, actor);
            return;
        }
        String title = c.channel() == Channel.PUSH ? text.pushTitle() : text.emailSubject();
        String body = c.channel() == Channel.PUSH ? text.pushBody() : text.emailBody();
        OutgoingMessage message = new OutgoingMessage(society, c.id(), c.notificationId(), c.inboxItemId(), c.memberId(), c.channel(), c.priority(),
                c.type(), title, body, c.attemptCount(), to);
        Optional<DeliveryReason> skip = sender.get().skipBeforeSend(message);
        if (skip.isPresent()) {
            worker.finish(c, leaseUntil, AttemptResult.NOT_SENT, skip.get(), Finish.SKIPPED, null, actor);
            return;
        }
        SendResult result = null;
        for (int i = 0; i < retryDelaysMillis.length; i++) {
            if (retryDelaysMillis[i] > 0) {
                try {
                    if (stopping.await(retryDelaysMillis[i], TimeUnit.MILLISECONDS) && result != null) {
                        break; // B-115: the server stops, so there is no other try; the result of the last one is known and is recorded
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return; // the server stops: the lease runs out and the Delivery ends as INTERRUPTED, never sent again
                }
            }
            try {
                result = sender.get().send(message);
            } catch (RuntimeException e) {
                result = SendResult.permanent(DeliveryReason.PROVIDER_ERROR); // it may have been sent: never again
            }
            if (result.outcome() != ChannelSender.Outcome.TEMPORARY_FAILURE) {
                break;
            }
        }
        switch (result.outcome()) {
            case ACCEPTED -> worker.finish(c, leaseUntil, AttemptResult.ACCEPTED, null, Finish.SENT, null, actor);
            case PERMANENT_FAILURE -> worker.finish(c, leaseUntil, AttemptResult.PERMANENT_FAILURE, result.reason(), Finish.FAILED, null, actor);
            // not Queued: the worker would send the masked text
            case TEMPORARY_FAILURE -> worker.finish(c, leaseUntil, AttemptResult.TEMPORARY_FAILURE, result.reason(), Finish.FAILED, null, actor);
        }
    }

    /**
     * B-115, first step of a stop: nothing that waits for a thread begins any more. A message with a stored text is found by the next start; one from memory cannot be
     * given back, because its text is nowhere else, and ends as Interrupted.
     */
    public void stopTaking() {
        stopping.countDown();
        executor.shutdown();
        executor.getQueue().removeIf(waiting -> ((Future<?>) waiting).cancel(false));
    }

    /** Second step: waits for what is being sent, at most until {@code deadline} ({@link System#nanoTime}); false when some of it still runs. */
    public boolean awaitResults(long deadline) throws InterruptedException {
        return executor.awaitTermination(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
    }

    /** Last step, also the only one when a bean is destroyed without an ordered stop. */
    @PreDestroy
    public void end() {
        stopTaking();
        executor.shutdownNow();
    }
}
