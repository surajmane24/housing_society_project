package com.hsp.notification.delivery;

import com.hsp.common.audit.AuditLog;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.notification.api.ChannelSender.OutgoingMessage;
import com.hsp.notification.api.ChannelSender.SendResult;
import com.hsp.notification.api.ChannelSender;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.config.NotificationProperties;
import com.hsp.notification.entity.AttemptResult;
import com.hsp.notification.store.NotificationStore.ClaimedDelivery;
import com.hsp.notification.store.NotificationStore.Finish;
import com.hsp.notification.store.NotificationStore;
import com.hsp.people.service.NotificationContacts.ContactFacts;
import com.hsp.people.service.NotificationContacts;
import jakarta.annotation.PreDestroy;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.BiFunction;
import java.util.function.IntSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Design 5.4 "Sending": claims due Deliveries ({@code SKIP LOCKED}, 2-minute lease, one more attempt, an open attempt row) and
 * commits; checks the person is still Active and, for a relation-bound Category with a flat, still linked to that flat
 * ({@link LinkChecks}, SEC-7); calls the {@link ChannelSender} on a pool of 4 threads; then records the result in
 * its own transaction: accepted → Sent; permanent → Failed (AC-8.3); temporary → Queued again after 1, 5, 30 minutes, Failed after
 * the 4th attempt (AC-8.2); a message to a former mailbox is tried for 3 days ({@link RetryPolicy}, B-114). A place of the day belongs to a message, not to a try. A lease that ran out with an open attempt (server stopped during the call) → Failed {@code INTERRUPTED},
 * never sent again (R-1, AC-8.4). The wait for an answer ({@code sendWait}) counts per Delivery from the start of its own call; a call
 * that started and got no answer in time is Failed {@code INTERRUPTED} and never retried (R-1); a call that never started because no
 * send thread was free in time goes back to the queue unsent (BUG-2, rework round 3). Attempt rows hold no text, address or token
 * (AC-8.7); the inbox is never touched (AC-8.8).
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
    /** The calls of this server that are waiting for a send thread or being sent. */
    private final Set<SendTask> live = ConcurrentHashMap.newKeySet();
    /** Held (read) by every round from its claim to its last result; the stop takes the write side when all of them are done (B-115). */
    private final ReentrantReadWriteLock rounds = new ReentrantReadWriteLock();
    private volatile boolean stopping;
    private volatile boolean cutOff;
    private PushChecks pushChecks;
    private LinkChecks linkChecks;
    private SourceChecks sourceChecks;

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
        return inRound(this::sendAllDue);
    }

    private int sendAllDue() {
        String actor = AuditLog.currentActor();
        int total = 0;
        while (true) {
            if (stopping) {
                return total;
            }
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
            int requeued = send(claimed, leaseUntil, actor);
            total += claimed.size() - requeued;
            // BUG-2: when calls had to go back to the queue the send threads are busy; the next round of the worker takes them
            if (requeued > 0 || claimed.size() < properties.deliveryBatch()) {
                return total;
            }
        }
    }

    /** Sends the waiting Deliveries of one Notification now (test message) in the name of {@code actor}; ones a worker holds are left to it. */
    public int sendNow(UUID notificationId, String actor) {
        return sendOf(actor, (now, leaseUntil) -> store.claimDeliveriesOf(notificationId, now, leaseUntil, actor));
    }

    /** As {@link #sendNow}, for a message that every round may find, too (B-112): one that waits for its next try or for the next day is left alone. */
    public int sendIfDue(UUID notificationId, String actor) {
        return sendOf(actor, (now, leaseUntil) -> store.claimDueDeliveriesOf(notificationId, now, leaseUntil, actor));
    }

    private int sendOf(String actor, BiFunction<Instant, Instant, List<ClaimedDelivery>> claim) {
        return inRound(() -> stopping ? 0 : claimAndSend(actor, claim));
    }

    /** Runs a round unless the server has stopped; the stop waits for its end. */
    private int inRound(IntSupplier round) {
        if (!rounds.readLock().tryLock()) {
            return 0;
        }
        try {
            return round.getAsInt();
        } finally {
            rounds.readLock().unlock();
        }
    }

    private int claimAndSend(String actor, BiFunction<Instant, Instant, List<ClaimedDelivery>> claim) {
        Instant now = clock.instant();
        Instant leaseUntil = lease(now);
        List<ClaimedDelivery> claimed = tx.execute(s -> claim.apply(now, leaseUntil));
        if (claimed == null || claimed.isEmpty()) {
            return 0;
        }
        return claimed.size() - send(claimed, leaseUntil, actor);
    }

    private Instant lease(Instant now) {
        // the database keeps microseconds; the lease is compared again when the result is written
        return now.plus(properties.lease()).truncatedTo(ChronoUnit.MICROS);
    }

    /** Sends a claimed batch; the number of Deliveries whose call never started and that went back to the queue (BUG-2). */
    private int send(List<ClaimedDelivery> claimed, Instant leaseUntil, String actor) {
        UUID society = SocietyContext.require();
        long startBy = startBy(System.nanoTime());
        Map<UUID, ContactFacts> facts = readTx.execute(s -> contacts.contacts(claimed.stream().map(ClaimedDelivery::memberId).distinct().toList()));
        Map<ClaimedDelivery, SendTask> calls = new LinkedHashMap<>();
        LinkChecks.Round linkRound = linkChecks.round(claimed);
        SourceChecks.Round sourceRound = sourceChecks.round(claimed);
        PushChecks.Round pushRound = pushChecks.round(claimed, clock.instant());
        for (ClaimedDelivery c : claimed) {
            ContactFacts f = facts == null ? null : facts.get(c.memberId());
            // B-091: a message to a former mailbox is about the address of the person himself and goes to the mailbox he had, whatever his status is now
            if (c.held() == null && (f == null || !f.isActive())) {
                // E-17: the person left or was deactivated after the Notification was made
                finish(c, leaseUntil, AttemptResult.NOT_SENT, DeliveryReason.PERSON_NOT_ACTIVE, Finish.SKIPPED, null, actor);
                continue;
            }
            if (linkRound.noLongerLinked(c)) {
                // SEC-7 (T-END): a money Notification of a flat whose link ended or whose relation changed since it was made (R-6a)
                finish(c, leaseUntil, AttemptResult.NOT_SENT, DeliveryReason.NO_LONGER_LINKED, Finish.SKIPPED, null, actor);
                continue;
            }
            // F-008 AC-12.8: the Source was closed while the Delivery waited; when its gate failed, a later round asks again
            SourceChecks.Answer source = sourceRound.of(c);
            if (source == SourceChecks.Answer.CLOSED) {
                finish(c, leaseUntil, AttemptResult.NOT_SENT, DeliveryReason.SOURCE_CLOSED, Finish.SKIPPED, null, actor);
                continue;
            }
            if (source == SourceChecks.Answer.UNKNOWN) {
                // not sent and not counted: the Channel was not asked, so the try that asks it first takes the place of the day (B-114)
                tryAgain(c, leaseUntil, AttemptResult.NOT_SENT, DeliveryReason.PROVIDER_ERROR, actor);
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
            if (c.held() != null && HeldMails.over(c.held().since(), clock.instant())) {
                // no server looked at it in time: Failed with the reason of its last try; Skipped when it never had one
                boolean tried = c.earlier().reason() != null;
                finish(c, leaseUntil, AttemptResult.NOT_SENT, tried ? c.earlier().reason() : DeliveryReason.DAILY_EMAIL_LIMIT, tried ? Finish.FAILED : Finish.SKIPPED, null, actor);
                continue;
            }
            OutgoingMessage message = new OutgoingMessage(society, c.id(), c.notificationId(), c.inboxItemId(), c.memberId(), c.channel(),
                    c.priority(), c.type(), c.title(), c.body(), c.earlier().sends() + 1,
                    c.held() == null ? null : EmailAddress.parse(c.held().toAddress()).orElse(null));
            // SEC-5 (T-E0b): the check before the send (the e-mail daily slot, AC-18.6) runs inside the call, on the send thread, after the
            // call has started: a call that never starts (BUG-2, put back in the queue) has taken nothing and takes it once, in the round
            // that really sends it. A skip found there finishes the Delivery as Skipped like before.
            SendTask task = new SendTask(() -> SocietyContext.runAs(society, () -> {
                Optional<DeliveryReason> skip = sender.get().skipBeforeSend(message);
                return skip.isPresent() ? CallResult.skipped(skip.get()) : CallResult.sent(sender.get().send(message));
            }), startBy);
            live.add(task); // before it is handed over: the stop finds every call that a thread can still take
            try {
                task.future = pool.submit(task);
            } catch (RejectedExecutionException e) {
                task.withdraw(); // B-112: the server stops. Nothing reached a provider, so the message goes back to the queue for the next start
            }
            calls.put(c, task);
        }
        try {
            return results(calls, leaseUntil, actor);
        } finally {
            live.removeAll(calls.values());
        }
    }

    /** Waits for the calls of a batch in their order and writes each result; the number that went back to the queue. */
    private int results(Map<ClaimedDelivery, SendTask> calls, Instant leaseUntil, String actor) {
        int requeued = 0;
        for (Map.Entry<ClaimedDelivery, SendTask> call : calls.entrySet()) {
            ClaimedDelivery c = call.getKey();
            SendTask task = call.getValue();
            SendResult result;
            try {
                CallResult answer = task.await(properties.sendWait().toNanos());
                if (answer.skipped() != null) {
                    // for example the e-mail daily limit (AC-18.6): the sender has not counted this message
                    finish(c, leaseUntil, AttemptResult.NOT_SENT, answer.skipped(), Finish.SKIPPED, null, actor);
                    continue;
                }
                result = answer.sent();
            } catch (SendTask.NotStarted e) {
                // BUG-2: its call never started (no free send thread in time): nothing reached a provider, so it goes back to the queue
                requeued += requeue(c, leaseUntil, actor) ? 1 : 0;
                continue;
            } catch (TimeoutException e) {
                // the call started and the provider did not answer within the wait, counted from that start: it may have sent, so it
                // is never tried again (R-1)
                task.future.cancel(true);
                log.error("Delivery {} ({} {}): no answer from the provider in time", c.id(), c.channel(), c.type());
                finish(c, leaseUntil, AttemptResult.INTERRUPTED, DeliveryReason.INTERRUPTED, Finish.FAILED, null, actor);
                continue;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                // the server stops: calls that never started go back to the queue; started ones keep their lease, and the next round
                // marks their open attempts INTERRUPTED (R-1)
                calls.forEach((d, t) -> {
                    if (t.withdraw()) {
                        try {
                            requeue(d, leaseUntil, actor);
                        } catch (RuntimeException ignored) {
                            // the lease runs out and the next round marks it INTERRUPTED: lost, never doubled
                        }
                    }
                });
                return requeued;
            } catch (ExecutionException e) {
                log.error("Delivery {} ({} {}): the sender failed: {}", c.id(), c.channel(), c.type(), e.getCause().getClass().getSimpleName());
                result = SendResult.permanent(DeliveryReason.PROVIDER_ERROR);
            }
            record(c, leaseUntil, result, actor);
        }
        return requeued;
    }

    /**
     * The newest moment a call of this batch may still start (BUG-2): it then has its full wait ({@code sendWait}) and the result is
     * written with time to spare before the lease runs out (lease minus twice the wait: 60 s with the defaults). Later ones go back to
     * the queue unsent.
     */
    private long startBy(long batchStart) {
        long budget = properties.lease().toNanos() - 2 * properties.sendWait().toNanos();
        return batchStart + Math.max(0, budget);
    }

    private boolean requeue(ClaimedDelivery c, Instant leaseUntil, String actor) {
        Boolean done = tx.execute(s -> store.requeueNotStarted(c.id(), c.attemptId(), leaseUntil, clock.instant(), actor));
        if (!Boolean.TRUE.equals(done)) {
            log.warn("Delivery {} was no longer held by this server; it is not put back in the queue", c.id());
            return false;
        }
        log.info("Delivery {} ({} {}): no send thread in time, back in the queue", c.id(), c.channel(), c.type());
        return true;
    }

    /** What a started call ended with: the provider's answer, or the reason the sender skipped it just before the call (SEC-5). */
    record CallResult(SendResult sent, DeliveryReason skipped) {

        static CallResult sent(SendResult result) {
            return new CallResult(result, null);
        }

        static CallResult skipped(DeliveryReason reason) {
            return new CallResult(null, reason);
        }
    }

    /**
     * One provider call on the pool (BUG-2). It starts only once ({@link #withdraw} and the start race on one state) and only before
     * {@code startBy}; the caller waits for each call from its own start, never from the start of the batch.
     */
    static final class SendTask implements Callable<CallResult> {

        private static final int WAITING = 0;
        private static final int STARTED = 1;
        private static final int WITHDRAWN = 2;

        /** The call never started and never will: nothing reached a provider. */
        static final class NotStarted extends Exception {
            NotStarted() {
                super(null, null, false, false);
            }
        }

        private final Callable<CallResult> call;
        private final long startBy;
        private final Runnable betweenStartSteps;
        private final AtomicInteger state = new AtomicInteger(WAITING);
        private final CountDownLatch decided = new CountDownLatch(1);
        private volatile long startedAt;
        volatile Future<CallResult> future;

        SendTask(Callable<CallResult> call, long startBy) {
            this(call, startBy, () -> {});
        }

        /** Only for the test of the order (B-081): {@code betweenStartSteps} runs on the send thread between the two steps of the start. */
        SendTask(Callable<CallResult> call, long startBy, Runnable betweenStartSteps) {
            this.call = call;
            this.startBy = startBy;
            this.betweenStartSteps = betweenStartSteps;
        }

        @Override
        public CallResult call() throws Exception {
            if (System.nanoTime() - startBy >= 0) {
                withdraw();
                return null;
            }
            // B-081: the time first, then the state. Whoever reads STARTED also reads the time; the other way round await() could count its
            // wait from 0 and give a message up at once ("no answer from the provider in time"), which is then never sent again
            startedAt = System.nanoTime();
            betweenStartSteps.run();
            if (!state.compareAndSet(WAITING, STARTED)) {
                return null; // withdrawn by the caller meanwhile; nobody reads the time then
            }
            decided.countDown();
            return call.call();
        }

        /** True when this call can no longer start (it had not started); false when it started. */
        boolean withdraw() {
            boolean withdrawn = state.compareAndSet(WAITING, WITHDRAWN) || state.get() == WITHDRAWN;
            if (withdrawn) {
                decided.countDown();
                Future<CallResult> f = future;
                if (f != null) {
                    f.cancel(false);
                }
            }
            return withdrawn;
        }

        /** The answer, waiting at most {@code waitNanos} from the call's own start; {@link NotStarted} when it never started. */
        CallResult await(long waitNanos) throws NotStarted, TimeoutException, InterruptedException, ExecutionException {
            while (state.get() == WAITING) {
                long left = startBy - System.nanoTime();
                if (left <= 0 || !decided.await(left, TimeUnit.NANOSECONDS)) {
                    withdraw(); // false when it started just now: the loop ends with STARTED
                }
            }
            if (state.get() == WITHDRAWN) {
                throw new NotStarted();
            }
            long left = startedAt + waitNanos - System.nanoTime();
            return future.get(Math.max(0, left), TimeUnit.NANOSECONDS);
        }
    }

    private void record(ClaimedDelivery c, Instant leaseUntil, SendResult result, String actor) {
        switch (result.outcome()) {
            case ACCEPTED -> finish(c, leaseUntil, AttemptResult.ACCEPTED, null, Finish.SENT, null, actor);
            case PERMANENT_FAILURE -> finish(c, leaseUntil, AttemptResult.PERMANENT_FAILURE, result.reason(), Finish.FAILED, null, actor);
            case TEMPORARY_FAILURE -> tryAgain(c, leaseUntil, AttemptResult.TEMPORARY_FAILURE, result.reason(), actor);
        }
    }

    /** Back to the queue until its next try, or Failed when it has none left. */
    private void tryAgain(ClaimedDelivery c, Instant leaseUntil, AttemptResult attempt, DeliveryReason reason, String actor) {
        Instant now = clock.instant();
        Optional<Instant> retryAt = c.held() == null ? RetryPolicy.retryAt(c.attemptCount(), now) : RetryPolicy.retryHeldAt(c.attemptCount(), now, c.held().since());
        finish(c, leaseUntil, attempt, reason, retryAt.isPresent() ? Finish.QUEUED : Finish.FAILED, retryAt.orElse(null), actor);
    }

    void finish(ClaimedDelivery c, Instant leaseUntil, AttemptResult attempt, DeliveryReason reason, Finish finish, Instant retryAt,
            String actor) {
        if (cutOff) {
            // B-115: the wait of the stop is over and the call was ended, so its answer says nothing about the message. The lease runs out: Interrupted, never sent again
            log.warn("Delivery {} ({} {}): the server stopped before its result was known", c.id(), c.channel(), c.type());
            return;
        }
        Boolean done = tx.execute(s -> {
            boolean finished = store.finish(c.id(), c.attemptId(), leaseUntil, attempt.name(), reason, finish, retryAt, clock.instant(), actor);
            if (finished && c.held() != null && finish != Finish.QUEUED) {
                store.forgetHeldMail(c.id()); // together with the result: never sent twice, and the address is not kept
            }
            return finished;
        });
        if (!Boolean.TRUE.equals(done)) {
            log.warn("Delivery {} was no longer held by this server; its result {} is not recorded", c.id(), attempt);
        }
    }

    /** T-C4 (slice C): set by Spring; a setter so the push checks stay apart from the constructor (other slices add checks there). */
    @org.springframework.beans.factory.annotation.Autowired
    void setPushChecks(PushChecks pushChecks) {
        this.pushChecks = pushChecks;
    }

    /** SEC-7 (T-END): set by Spring, the same way as the push checks. */
    @org.springframework.beans.factory.annotation.Autowired
    void setLinkChecks(LinkChecks linkChecks) {
        this.linkChecks = linkChecks;
    }

    /** F-008: set by Spring, the same way as the push checks. */
    @org.springframework.beans.factory.annotation.Autowired
    void setSourceChecks(SourceChecks sourceChecks) {
        this.sourceChecks = sourceChecks;
    }

    /** The Source checks, also for the dispatcher. */
    SourceChecks.Round sourceRound(List<ClaimedDelivery> claimed) {
        return sourceChecks.round(claimed);
    }

    /** The link checks of SEC-7, also for the dispatcher (one batch of its claimed Deliveries). */
    LinkChecks.Round linkRound(List<ClaimedDelivery> claimed) {
        return linkChecks.round(claimed);
    }

    /** B-115, first step of a stop: no round claims anything more, and what is claimed and not started goes back to the queue (its round does that). */
    public void stopTaking() {
        stopping = true;
        pool.shutdown();
        live.forEach(SendTask::withdraw);
    }

    /** Second step: waits until every started call has its result written, at most until {@code deadline} ({@link System#nanoTime}); false when some have not. */
    public boolean awaitResults(long deadline) throws InterruptedException {
        // the lock is kept: no round begins any more
        return rounds.isWriteLockedByCurrentThread() || rounds.writeLock().tryLock(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
    }

    /** Last step, also the only one when a bean is destroyed without an ordered stop (a start that failed): what still runs is ended, its result is not known. */
    @PreDestroy
    public void end() {
        stopTaking();
        cutOff = true;
        pool.shutdownNow();
    }
}
