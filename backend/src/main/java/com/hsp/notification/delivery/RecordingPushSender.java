package com.hsp.notification.delivery;

import com.hsp.notification.api.ChannelSender.SendResult;
import com.hsp.notification.api.Priority;
import com.hsp.notification.device.DeviceRegistration;
import com.hsp.notification.device.DeviceRegistration.Provider;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The push stand-in of local, test, dev and CI ({@code hsp.notification.push.mode=recording}, design 5.7, AC-19.4): takes every push
 * for both providers and keeps the last {@value #KEEP} in memory instead of sending them, so no Firebase or Apple account is needed.
 * Switches for tests, as {@code RecordingLoginCodeSender}: answers per phone, a delay, an exception. Refused in staging and production
 * ({@link PushChannelGuard}, AC-19.3). Keeps no token: only the registration and installation ids.
 */
public class RecordingPushSender implements PushSender {

    /** How many pushes are kept. */
    public static final int KEEP = 1_000;

    private static final Logger log = LoggerFactory.getLogger(RecordingPushSender.class);

    /** One push as a phone would have got it: the ids of the phone and exactly the payload (title, body, Inbox item id). */
    public record RecordedPush(UUID registrationId, UUID installationId, UUID memberId, Provider provider, String title, String body,
            UUID inboxItemId, Priority priority, Instant at) {

        @Override
        public String toString() {
            return "RecordedPush[" + provider + " " + installationId + " item " + inboxItemId + "]";
        }
    }

    private final Clock clock;
    private final Deque<RecordedPush> kept = new ArrayDeque<>();
    private final Map<UUID, Queue<SendResult>> answers = new ConcurrentHashMap<>();
    private final Queue<SendResult> answersForAll = new ConcurrentLinkedQueue<>();
    private volatile long delayMillis;
    private volatile RuntimeException failure;

    public RecordingPushSender(Clock clock) {
        this.clock = clock;
        log.warn("Push messages are only recorded in memory on this server (hsp.notification.push.mode=recording)");
    }

    @Override
    public boolean handles(Provider provider) {
        return true;
    }

    @Override
    public boolean isSetUp() {
        return true;
    }

    @Override
    public String label() {
        return "recording";
    }

    @Override
    public SendResult send(DeviceRegistration phone, PushMessage message) {
        if (delayMillis > 0) {
            try {
                Thread.sleep(delayMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return SendResult.permanent(com.hsp.notification.api.DeliveryReason.TIMEOUT);
            }
        }
        RuntimeException f = failure;
        if (f != null) {
            throw f;
        }
        Queue<SendResult> own = answers.get(phone.installationId());
        SendResult answer = own != null && !own.isEmpty() ? own.poll() : answersForAll.poll();
        if (answer == null || answer.outcome() == com.hsp.notification.api.ChannelSender.Outcome.ACCEPTED) {
            synchronized (kept) {
                kept.addLast(new RecordedPush(phone.id(), phone.installationId(), phone.memberId(), phone.provider(), message.title(),
                        message.body(), message.inboxItemId(), message.priority(), clock.instant()));
                while (kept.size() > KEEP) {
                    kept.removeFirst();
                }
            }
            return SendResult.accepted();
        }
        return answer;
    }

    /** The pushes phones got, oldest first. */
    public List<RecordedPush> sent() {
        synchronized (kept) {
            return List.copyOf(kept);
        }
    }

    public List<RecordedPush> sentTo(UUID memberId) {
        return sent().stream().filter(p -> p.memberId().equals(memberId)).toList();
    }

    /** The next answers for one phone (installation), in order; afterwards it accepts. */
    public void answerFor(UUID installationId, SendResult... results) {
        answers.computeIfAbsent(installationId, k -> new ConcurrentLinkedQueue<>()).addAll(List.of(results));
    }

    /** The next answers for any phone without its own answers. */
    public void answer(SendResult... results) {
        answersForAll.addAll(List.of(results));
    }

    public void delay(long millis) {
        delayMillis = millis;
    }

    public void failWith(RuntimeException e) {
        failure = e;
    }

    public void reset() {
        synchronized (kept) {
            kept.clear();
        }
        answers.clear();
        answersForAll.clear();
        delayMillis = 0;
        failure = null;
    }
}
