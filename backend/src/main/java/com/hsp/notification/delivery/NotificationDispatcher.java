package com.hsp.notification.delivery;

import com.hsp.common.audit.AuditLog;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.notification.api.ChannelSender;
import com.hsp.notification.api.ChannelSender.OutgoingMessage;
import com.hsp.notification.api.ChannelSender.SendResult;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.api.NotificationTypeDefinition;
import com.hsp.notification.api.Value;
import com.hsp.notification.config.NotificationProperties;
import com.hsp.notification.entity.AttemptResult;
import com.hsp.notification.entity.Notification;
import com.hsp.notification.repository.NotificationRepository;
import com.hsp.notification.store.NotificationStore;
import com.hsp.notification.store.NotificationStore.ClaimedDelivery;
import com.hsp.notification.store.NotificationStore.Finish;
import com.hsp.notification.template.TemplateException;
import com.hsp.notification.template.TemplateRenderer;
import com.hsp.notification.template.TemplateRenderer.Rendered;
import jakarta.annotation.PreDestroy;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
 */
@Component
public class NotificationDispatcher {

    private static final Logger log = LoggerFactory.getLogger(NotificationDispatcher.class);

    private final NotificationStore store;
    private final NotificationRepository notifications;
    private final ChannelSenders senders;
    private final TemplateRenderer renderer;
    private final DeliveryWorker worker;
    private final NotificationProperties properties;
    private final Clock clock;
    private final boolean async;
    private final long[] retryDelaysMillis;
    private final ExecutorService executor = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "notification-dispatcher");
        t.setDaemon(true);
        return t;
    });

    @Autowired
    public NotificationDispatcher(NotificationStore store, NotificationRepository notifications, ChannelSenders senders, TemplateRenderer renderer,
            DeliveryWorker worker, NotificationProperties properties, Clock clock, @org.springframework.beans.factory.annotation.Value("${hsp.notification.async:true}") boolean async,
            @org.springframework.beans.factory.annotation.Value("${hsp.notification.dispatch-retry-millis:0,5000,20000}") long[] retryDelaysMillis) {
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
     */
    public void sendAfterCommit(UUID requestId, NotificationTypeDefinition type, Map<String, Value> values, EmailAddress to) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("The dispatcher is called inside the transaction of requestNow");
        }
        UUID society = SocietyContext.require();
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
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                Future<?> done = executor.submit(() -> SocietyContext.runAs(society, () -> sendAll(type, secret, to, claimed, languageOf, leaseUntil, actor)));
                if (!async) {
                    try {
                        done.get(2, TimeUnit.MINUTES);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } catch (ExecutionException | TimeoutException e) {
                        log.error("The dispatcher of {} failed: {}", type.code(), e.getClass().getSimpleName());
                    }
                }
            }
        });
    }

    private void sendAll(NotificationTypeDefinition type, Map<String, Value> values, EmailAddress to, List<ClaimedDelivery> claimed, Map<UUID, String> languageOf,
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
                sendOne(society, type, values, to, c, languageOf.getOrDefault(c.notificationId(), "en"), leaseUntil, actor);
            } catch (RuntimeException e) {
                // a Delivery that was claimed is always finished: the lease would otherwise end it as INTERRUPTED later
                log.error("Delivery {} ({} {}): the dispatcher failed: {}", c.id(), c.channel(), c.type(), e.getClass().getSimpleName());
                worker.finish(c, leaseUntil, AttemptResult.PERMANENT_FAILURE, DeliveryReason.PROVIDER_ERROR, Finish.FAILED, null, actor);
            }
        }
    }

    private void sendOne(UUID society, NotificationTypeDefinition type, Map<String, Value> values, EmailAddress to, ClaimedDelivery c, String language, Instant leaseUntil,
            String actor) {
        Optional<ChannelSender> sender = senders.of(c.channel());
        if (sender.isEmpty()) {
            worker.finish(c, leaseUntil, AttemptResult.NOT_SENT, DeliveryReason.NOT_SET_UP, Finish.SKIPPED, null, actor);
            return;
        }
        Rendered text;
        try {
            text = renderer.render(type, language, values);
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
                    Thread.sleep(retryDelaysMillis[i]);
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

    @PreDestroy
    void stop() {
        executor.shutdownNow();
    }
}
