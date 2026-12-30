package com.hsp.notification.delivery;

import com.hsp.notification.api.Channel;
import com.hsp.notification.api.ChannelSender;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.device.DeviceRegistration;
import com.hsp.notification.device.DeviceStore;
import com.hsp.notification.delivery.PushSender.PushMessage;
import jakarta.annotation.PreDestroy;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The {@link ChannelSender} of PUSH (design 5.7): sends the Delivery to every phone of the member that can get a push now (open
 * session), each through the {@link PushSender} of its provider, the phones at the same time. The Delivery is Sent when any phone took
 * it; otherwise the worst answer counts: a permanent answer beats a temporary one, so a phone that may have the message never gets it
 * again (R-1). A phone the provider no longer knows is deleted at once (AC-7.5); when that is the only permanent answer and others were
 * temporary, the Delivery is tried again for the remaining phones (nobody got it). Created by {@link PushConfiguration} for the modes
 * {@code recording} and {@code providers}. Logs carry ids and reason codes only (AC-18.3).
 */
public class PushChannelSender implements ChannelSender {

    private static final Logger log = LoggerFactory.getLogger(PushChannelSender.class);

    private final DeviceStore devices;
    private final List<PushSender> senders;
    private final TransactionTemplate tx;
    private final TransactionTemplate readTx;
    private final Clock clock;
    private final Duration wait;
    private final ExecutorService phones = Executors.newThreadPerTaskExecutor(Thread.ofVirtual().name("push-phone-", 0).factory());

    public PushChannelSender(DeviceStore devices, List<PushSender> senders, PlatformTransactionManager transactions, Clock clock,
            PushProperties properties) {
        this.devices = devices;
        this.senders = List.copyOf(senders);
        this.tx = new TransactionTemplate(transactions);
        this.readTx = new TransactionTemplate(transactions);
        this.readTx.setReadOnly(true);
        this.clock = clock;
        // every provider call has its own limits; this is only the backstop for a call that hangs anyway (below the worker's 30 s)
        this.wait = properties.connectTimeout().plus(properties.readTimeout()).plusSeconds(5);
    }

    @Override
    public Channel channel() {
        return Channel.PUSH;
    }

    @Override
    public boolean isSetUp() {
        return senders.stream().anyMatch(PushSender::isSetUp);
    }

    /** What the start-up line shows (AC-19.2): {@code recording}, {@code FCM}, {@code FCM+APNs} or {@code off}. */
    public String setUpLabel() {
        List<String> on = senders.stream().filter(PushSender::isSetUp).map(PushSender::label).toList();
        return on.isEmpty() ? "off" : String.join("+", on);
    }

    /** At creation (design 5.4): no phone → {@code NO_DEVICE} (AC-7.6); only phones whose provider is off, or whose token this server cannot read → {@code NOT_SET_UP}. */
    @Override
    public Optional<DeliveryReason> unreachable(UUID memberId) {
        List<DeviceRegistration> own = devices.ofMember(memberId, clock.instant());
        if (own.isEmpty()) {
            return Optional.of(DeliveryReason.NO_DEVICE);
        }
        return own.stream().anyMatch(p -> p.pushToken() != null && senderFor(p).isPresent()) ? Optional.empty() : Optional.of(DeliveryReason.NOT_SET_UP);
    }

    @Override
    public SendResult send(OutgoingMessage message) {
        List<DeviceRegistration> own = readTx.execute(s -> devices.ofMember(message.memberId(), clock.instant()));
        if (own == null || own.isEmpty()) {
            // the phones went (logout) after the Notification was made
            return SendResult.permanent(DeliveryReason.NO_DEVICE);
        }
        PushMessage push = new PushMessage(message.title(), message.body(), message.inboxItemId(), message.priority());
        Map<DeviceRegistration, Future<SendResult>> calls = new LinkedHashMap<>();
        Map<DeviceRegistration, SendResult> results = new LinkedHashMap<>();
        for (DeviceRegistration phone : own) {
            Optional<PushSender> sender = senderFor(phone);
            if (sender.isEmpty() || phone.pushToken() == null) { // B-044: no key for its token on this server; the registration stays
                results.put(phone, SendResult.permanent(DeliveryReason.NOT_SET_UP));
            } else {
                calls.put(phone, phones.submit(() -> sender.get().send(phone, push)));
            }
        }
        long until = System.nanoTime() + wait.toNanos();
        for (Map.Entry<DeviceRegistration, Future<SendResult>> call : calls.entrySet()) {
            results.put(call.getKey(), answer(call.getKey(), call.getValue(), until, message));
        }
        List<UUID> gone = new ArrayList<>();
        for (Map.Entry<DeviceRegistration, SendResult> r : results.entrySet()) {
            if (r.getValue().reason() == DeliveryReason.DEVICE_NOT_REGISTERED) {
                gone.add(r.getKey().id());
            }
        }
        if (!gone.isEmpty()) {
            // AC-7.5, E-7: the provider no longer knows these phones (app removed or data cleared)
            tx.executeWithoutResult(s -> gone.forEach(devices::delete));
            log.info("Delivery {}: {} phone registrations removed, the provider no longer knows them", message.deliveryId(), gone.size());
        }
        return combine(results.values());
    }

    private SendResult answer(DeviceRegistration phone, Future<SendResult> call, long until, OutgoingMessage message) {
        try {
            SendResult r = call.get(Math.max(0, until - System.nanoTime()), TimeUnit.NANOSECONDS);
            if (r.outcome() != Outcome.ACCEPTED) {
                log.warn("Delivery {} to phone {} ({}): {} {}", message.deliveryId(), phone.id(), phone.provider(), r.outcome(), r.reason());
            }
            return r;
        } catch (TimeoutException e) {
            call.cancel(true);
            log.error("Delivery {} to phone {} ({}): no answer in time", message.deliveryId(), phone.id(), phone.provider());
            return SendResult.permanent(DeliveryReason.TIMEOUT);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            call.cancel(true);
            return SendResult.permanent(DeliveryReason.TIMEOUT);
        } catch (ExecutionException e) {
            log.error("Delivery {} to phone {} ({}): the sender failed: {}", message.deliveryId(), phone.id(), phone.provider(),
                    e.getCause().getClass().getSimpleName());
            return SendResult.permanent(DeliveryReason.PROVIDER_ERROR);
        }
    }

    /**
     * Any phone took it → accepted. Else a permanent answer that may hide a delivered message (anything but "not registered" and
     * "not set up") wins, so it is never sent again; else, when some phone failed only for now, try again later (the gone phones are
     * deleted); else the first permanent reason.
     */
    static SendResult combine(java.util.Collection<SendResult> results) {
        SendResult temporary = null;
        SendResult notThere = null;
        for (SendResult r : results) {
            switch (r.outcome()) {
                case ACCEPTED -> {
                    return SendResult.accepted();
                }
                case TEMPORARY_FAILURE -> temporary = temporary == null ? r : temporary;
                case PERMANENT_FAILURE -> {
                    if (r.reason() != DeliveryReason.DEVICE_NOT_REGISTERED && r.reason() != DeliveryReason.NOT_SET_UP) {
                        return results.stream().anyMatch(x -> x.outcome() == Outcome.ACCEPTED) ? SendResult.accepted() : r;
                    }
                    notThere = notThere == null ? r : notThere;
                }
            }
        }
        if (temporary != null) {
            return temporary;
        }
        return notThere != null ? notThere : SendResult.permanent(DeliveryReason.NO_DEVICE);
    }

    private Optional<PushSender> senderFor(DeviceRegistration phone) {
        return senders.stream().filter(s -> s.isSetUp() && s.handles(phone.provider())).findFirst();
    }

    @PreDestroy
    void stop() {
        phones.shutdownNow();
    }
}
