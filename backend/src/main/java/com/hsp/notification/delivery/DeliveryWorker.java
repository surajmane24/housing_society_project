package com.hsp.notification.delivery;

import com.hsp.common.audit.AuditLog;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.notification.api.ChannelSender;
import com.hsp.notification.api.ChannelSender.OutgoingMessage;
import com.hsp.notification.api.ChannelSender.SendResult;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.config.NotificationProperties;
import com.hsp.notification.entity.AttemptResult;
import com.hsp.notification.store.NotificationStore;
import com.hsp.notification.store.NotificationStore.ClaimedDelivery;
import com.hsp.notification.store.NotificationStore.Finish;
import com.hsp.people.service.NotificationContacts;
import com.hsp.people.service.NotificationContacts.ContactFacts;
import jakarta.annotation.PreDestroy;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Design 5.4 "Sending": claims due Deliveries ({@code SKIP LOCKED}, 2-minute lease, one more attempt, an open attempt row) and
 * commits; checks the person is still Active; calls the {@link ChannelSender} on a pool of 4 threads; then records the result in
 * its own transaction: accepted → Sent; permanent → Failed (AC-8.3); temporary → Queued again after 1, 5, 30 minutes, Failed after
 * the 4th attempt (AC-8.2). A lease that ran out with an open attempt (server stopped during the call) → Failed {@code INTERRUPTED},
 * never sent again (R-1, AC-8.4). Attempt rows hold no text, address or token (AC-8.7); the inbox is never touched (AC-8.8).
 * Runs with the society set, outside a transaction (the pool threads get the same society through {@code SocietyContext.runAs}).
 */
@Component
public class DeliveryWorker {

    private static final Logger log = LoggerFactory.getLogger(DeliveryWorker.class);

    private final NotificationStore store;
    private final ChannelSenders senders;
    private final NotificationContacts contacts;
    private final NotificationProperties properties;
    private final TransactionTemplate tx;
    private final TransactionTemplate readTx;
    private final Clock clock;
    private final ThreadPoolExecutor pool;
    private PushChecks pushChecks;

    public DeliveryWorker(NotificationStore store, ChannelSenders senders, NotificationContacts contacts, NotificationProperties properties,
            PlatformTransactionManager transactions, Clock clock) {
        this.store = store;
        this.senders = senders;
        this.contacts = contacts;
        this.properties = properties;
        this.tx = new TransactionTemplate(transactions);
        this.readTx = new TransactionTemplate(transactions);
        this.readTx.setReadOnly(true);
        this.clock = clock;
        this.pool = new ThreadPoolExecutor(properties.sendThreads(), properties.sendThreads(), 30, TimeUnit.SECONDS, new LinkedBlockingQueue<>(),
                runnable -> {
                    Thread t = new Thread(runnable, "notification-sender");
                    t.setDaemon(true);
                    return t;
                });
    }

    /** One round for the society of this thread: interrupted leases first, then due Deliveries in batches; the number handled. */
    public int sendDue() {
        String actor = AuditLog.currentActor();
        int total = 0;
        while (true) {
            Integer interrupted = tx.execute(s -> store.interruptExpired(clock.instant(), actor));
            if (interrupted != null && interrupted > 0) {
                log.warn("{} Deliveries were interrupted by a server stop and are not sent again", interrupted);
                total += interrupted;
            }
            Instant now = clock.instant();
            Instant leaseUntil = lease(now);
            List<ClaimedDelivery> claimed = tx.execute(s -> store.claimDeliveries(now, leaseUntil, properties.deliveryBatch(), actor));
            if (claimed == null || claimed.isEmpty()) {
                return total;
            }
            send(claimed, leaseUntil, actor);
            total += claimed.size();
            if (claimed.size() < properties.deliveryBatch()) {
                return total;
            }
        }
    }

    /** Sends the waiting Deliveries of one Notification now (test message, e-mail code); ones a worker holds are left to it. */
    public int sendNow(UUID notificationId) {
        String actor = AuditLog.currentActor();
        Instant now = clock.instant();
        Instant leaseUntil = lease(now);
        List<ClaimedDelivery> claimed = tx.execute(s -> store.claimDeliveriesOf(notificationId, now, leaseUntil, actor));
        if (claimed == null || claimed.isEmpty()) {
            return 0;
        }
        send(claimed, leaseUntil, actor);
        return claimed.size();
    }

    private Instant lease(Instant now) {
        // the database keeps microseconds; the lease is compared again when the result is written
        return now.plus(properties.lease()).truncatedTo(ChronoUnit.MICROS);
    }

    private void send(List<ClaimedDelivery> claimed, Instant leaseUntil, String actor) {
        UUID society = SocietyContext.require();
        Map<UUID, ContactFacts> facts = readTx.execute(s -> contacts.contacts(claimed.stream().map(ClaimedDelivery::memberId).distinct().toList()));
        Map<ClaimedDelivery, Future<SendResult>> calls = new LinkedHashMap<>();
        List<ClaimedDelivery> notSent = new ArrayList<>();
        PushChecks.Round pushRound = pushChecks.round(claimed, clock.instant());
        for (ClaimedDelivery c : claimed) {
            ContactFacts f = facts == null ? null : facts.get(c.memberId());
            if (f == null || !f.isActive()) {
                // E-17: the person left or was deactivated after the Notification was made
                finish(c, leaseUntil, AttemptResult.NOT_SENT, DeliveryReason.PERSON_NOT_ACTIVE, Finish.SKIPPED, null, actor);
                continue;
            }
            // T-C4 (design 5.4 step 2, push part): a held push whose item was read, and the Normal pushes per hour
            Optional<DeliveryReason> pushSkip = pushRound.skip(c);
            if (pushSkip.isPresent()) {
                finish(c, leaseUntil, AttemptResult.NOT_SENT, pushSkip.get(), Finish.SKIPPED, null, actor);
                continue;
            }
            Optional<ChannelSender> sender = senders.of(c.channel());
            if (sender.isEmpty()) {
                finish(c, leaseUntil, AttemptResult.NOT_SENT, DeliveryReason.NOT_SET_UP, Finish.SKIPPED, null, actor);
                continue;
            }
            OutgoingMessage message = new OutgoingMessage(society, c.id(), c.notificationId(), c.inboxItemId(), c.memberId(), c.channel(),
                    c.priority(), c.type(), c.title(), c.body(), c.attemptCount());
            Optional<DeliveryReason> skip = sender.get().skipBeforeSend(message);
            if (skip.isPresent()) {
                // for example the e-mail daily limit (AC-18.6): the sender has not counted this message
                finish(c, leaseUntil, AttemptResult.NOT_SENT, skip.get(), Finish.SKIPPED, null, actor);
                continue;
            }
            calls.put(c, pool.submit(() -> SocietyContext.runAs(society, () -> sender.get().send(message))));
            notSent.add(c);
        }
        long waitUntil = System.nanoTime() + properties.sendWait().toNanos();
        for (Map.Entry<ClaimedDelivery, Future<SendResult>> call : calls.entrySet()) {
            ClaimedDelivery c = call.getKey();
            SendResult result;
            try {
                result = call.getValue().get(Math.max(0, waitUntil - System.nanoTime()), TimeUnit.NANOSECONDS);
            } catch (TimeoutException e) {
                // the provider did not answer in time: it may have sent, so this is never tried again (R-1)
                call.getValue().cancel(true);
                log.error("Delivery {} ({} {}): no answer from the provider in time", c.id(), c.channel(), c.type());
                finish(c, leaseUntil, AttemptResult.INTERRUPTED, DeliveryReason.INTERRUPTED, Finish.FAILED, null, actor);
                continue;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return; // the lease runs out; the next round marks the open attempts INTERRUPTED
            } catch (ExecutionException e) {
                log.error("Delivery {} ({} {}): the sender failed: {}", c.id(), c.channel(), c.type(), e.getCause().getClass().getSimpleName());
                result = SendResult.permanent(DeliveryReason.PROVIDER_ERROR);
            }
            record(c, leaseUntil, result, actor);
        }
    }

    private void record(ClaimedDelivery c, Instant leaseUntil, SendResult result, String actor) {
        switch (result.outcome()) {
            case ACCEPTED -> finish(c, leaseUntil, AttemptResult.ACCEPTED, null, Finish.SENT, null, actor);
            case PERMANENT_FAILURE -> finish(c, leaseUntil, AttemptResult.PERMANENT_FAILURE, result.reason(), Finish.FAILED, null, actor);
            case TEMPORARY_FAILURE -> {
                Optional<Instant> retryAt = RetryPolicy.retryAt(c.attemptCount(), clock.instant());
                finish(c, leaseUntil, AttemptResult.TEMPORARY_FAILURE, result.reason(), retryAt.isPresent() ? Finish.QUEUED : Finish.FAILED,
                        retryAt.orElse(null), actor);
            }
        }
    }

    void finish(ClaimedDelivery c, Instant leaseUntil, AttemptResult attempt, DeliveryReason reason, Finish finish, Instant retryAt,
            String actor) {
        Boolean done = tx.execute(s -> store.finish(c.id(), c.attemptId(), leaseUntil, attempt.name(), reason, finish, retryAt, clock.instant(),
                actor));
        if (!Boolean.TRUE.equals(done)) {
            log.warn("Delivery {} was no longer held by this server; its result {} is not recorded", c.id(), attempt);
        }
    }

    /** T-C4 (slice C): set by Spring; a setter so the push checks stay apart from the constructor (other slices add checks there). */
    @org.springframework.beans.factory.annotation.Autowired
    void setPushChecks(PushChecks pushChecks) {
        this.pushChecks = pushChecks;
    }

    @PreDestroy
    void stop() {
        pool.shutdownNow();
    }
}
