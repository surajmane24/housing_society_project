package com.hsp.notification;

import com.hsp.notification.api.Channel;
import com.hsp.notification.api.ChannelSender;
import com.hsp.notification.api.DeliveryReason;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * TEST ONLY: a {@link ChannelSender} that keeps what it was asked to send, with switches for the tests (as
 * {@code RecordingLoginCodeSender}): scripted answers, a delay, members without a device or address, "not set up", an exception.
 * Slice A has no real sender; slice B (e-mail) and C (push, {@code RecordingPushSender} in main) replace these beans.
 */
public class RecordingSender implements ChannelSender {

    private final Channel channel;
    private final List<OutgoingMessage> calls = new CopyOnWriteArrayList<>();
    private final Map<UUID, AtomicInteger> callsPerDelivery = new ConcurrentHashMap<>();
    private final Queue<SendResult> script = new ConcurrentLinkedQueue<>();
    private final Queue<DeliveryReason> skips = new ConcurrentLinkedQueue<>();
    private volatile java.util.function.Function<OutgoingMessage, Optional<DeliveryReason>> places = m -> Optional.empty();
    private final Set<UUID> unreachable = ConcurrentHashMap.newKeySet();
    private volatile long delayMillis;
    private volatile java.util.concurrent.CountDownLatch gate;
    private volatile boolean setUp = true;
    private volatile RuntimeException failure;
    private volatile SendResult always;
    private final java.util.concurrent.atomic.AtomicLong hangOnceMillis = new java.util.concurrent.atomic.AtomicLong();
    private volatile UUID hungDelivery;

    public RecordingSender(Channel channel) {
        this.channel = channel;
    }

    @Override
    public Channel channel() {
        return channel;
    }

    @Override
    public boolean isSetUp() {
        return setUp;
    }

    @Override
    public Optional<DeliveryReason> unreachable(UUID memberId) {
        return unreachable.contains(memberId)
                ? Optional.of(channel == Channel.PUSH ? DeliveryReason.NO_DEVICE : DeliveryReason.NO_CONFIRMED_EMAIL)
                : Optional.empty();
    }

    @Override
    public Optional<DeliveryReason> skipBeforeSend(OutgoingMessage message) {
        return Optional.ofNullable(skips.poll()).or(() -> places.apply(message));
    }

    /** Asks this for the place of every message, as the real sender asks the real counters. */
    public void placesFrom(java.util.function.Function<OutgoingMessage, Optional<DeliveryReason>> counters) {
        places = counters;
    }

    /** The next messages find no place of the day, for this reason; afterwards every message has one. */
    public void noPlace(DeliveryReason reason, int times) {
        for (int i = 0; i < times; i++) {
            skips.add(reason);
        }
    }

    @Override
    public SendResult send(OutgoingMessage message) {
        calls.add(message);
        callsPerDelivery.computeIfAbsent(message.deliveryId(), k -> new AtomicInteger()).incrementAndGet();
        java.util.concurrent.CountDownLatch held = gate;
        if (held != null) {
            try {
                held.await(60, java.util.concurrent.TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        long hang = hangOnceMillis.getAndSet(0);
        if (hang > 0) {
            hungDelivery = message.deliveryId();
        }
        long sleep = hang > 0 ? hang : delayMillis;
        if (sleep > 0) {
            try {
                Thread.sleep(sleep);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        RuntimeException f = failure;
        if (f != null) {
            throw f;
        }
        SendResult next = script.poll();
        SendResult all = always;
        return next != null ? next : all != null ? all : SendResult.accepted();
    }

    /** The next answers, in order; afterwards every call is accepted. */
    public void answer(SendResult... results) {
        script.addAll(List.of(results));
    }

    /** Every call without an answer of its own gets this one; null = accepted again. */
    public void answerAll(SendResult result) {
        always = result;
    }

    /** The next call (only that one) hangs this long, as a provider that stops answering; it returns early when interrupted. */
    public void hangOnce(long millis) {
        hangOnceMillis.set(millis);
    }

    /** The Delivery of the call that hung ({@link #hangOnce}), or null. */
    public UUID hungDelivery() {
        return hungDelivery;
    }

    /** Every call waits until the gate opens (at most a minute): a mail server that takes its time (B-046). */
    public void holdUntil(java.util.concurrent.CountDownLatch gate) {
        this.gate = gate;
    }

    public void delay(long millis) {
        delayMillis = millis;
    }

    public void setUp(boolean value) {
        setUp = value;
    }

    public void cannotReach(UUID member) {
        unreachable.add(member);
    }

    public void failWith(RuntimeException e) {
        failure = e;
    }

    public List<OutgoingMessage> calls() {
        return List.copyOf(calls);
    }

    public List<OutgoingMessage> callsFor(UUID member) {
        return calls.stream().filter(m -> m.memberId().equals(member)).toList();
    }

    public Map<UUID, AtomicInteger> callsPerDelivery() {
        return callsPerDelivery;
    }

    public void reset() {
        calls.clear();
        callsPerDelivery.clear();
        script.clear();
        skips.clear();
        places = m -> Optional.empty();
        unreachable.clear();
        delayMillis = 0;
        gate = null;
        setUp = true;
        failure = null;
        always = null;
        hangOnceMillis.set(0);
        hungDelivery = null;
    }
}
