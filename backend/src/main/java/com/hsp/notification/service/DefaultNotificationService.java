package com.hsp.notification.service;

import com.hsp.common.audit.AuditLog;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.api.DeliveryStatus;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.NotificationTypeDefinition;
import com.hsp.notification.api.Priority;
import com.hsp.notification.api.Recipient;
import com.hsp.notification.api.Value;
import com.hsp.notification.delivery.NotificationDispatcher;
import com.hsp.notification.email.MailBudget;
import com.hsp.notification.entity.DeliveryAttempt;
import com.hsp.notification.repository.DeliveryAttemptRepository;
import com.hsp.notification.repository.DeliveryRepository;
import com.hsp.notification.repository.NotificationRepository;
import com.hsp.notification.repository.NotificationRequestRepository;
import com.hsp.notification.store.NotificationStore;
import com.hsp.notification.store.NotificationStore.RequestRow;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The entry point of every feature (D-1, design 5.2). {@code request} is one insert of an outbox row in the caller's transaction
 * ({@code Propagation.MANDATORY}: a call outside a transaction is a programming error, trap 2); nothing is expanded or sent there
 * (trap 1). After the commit the event {@link NotificationsRequested} wakes the worker; after a rollback nothing exists (AC-1.2).
 */
@Service
public class DefaultNotificationService implements NotificationService {

    private final NotificationCatalogue catalogue;
    private final NotificationStore store;
    private final RequestCodec codec;
    private final ApplicationEventPublisher events;
    private final NotificationProcessor processor;
    private final NotificationRequestRepository requests;
    private final NotificationRepository notifications;
    private final DeliveryRepository deliveries;
    private final DeliveryAttemptRepository attempts;
    private final Clock clock;
    private final NotificationDispatcher dispatcher;
    private final SocietyNotificationSettingsService societySettings;
    private final MailBudget budget;

    public DefaultNotificationService(NotificationCatalogue catalogue, NotificationStore store, RequestCodec codec,
            ApplicationEventPublisher events, NotificationProcessor processor, NotificationRequestRepository requests,
            NotificationRepository notifications, DeliveryRepository deliveries, DeliveryAttemptRepository attempts, Clock clock, NotificationDispatcher dispatcher, SocietyNotificationSettingsService societySettings,
            MailBudget budget) {
        this.budget = budget;
        this.notifications = notifications;
        this.deliveries = deliveries;
        this.attempts = attempts;
        this.dispatcher = dispatcher;
        this.societySettings = societySettings;
        this.processor = processor;
        this.requests = requests;
        this.catalogue = catalogue;
        this.store = store;
        this.codec = codec;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean request(NotificationRequest request) {
        NotificationTypeDefinition type = check(request);
        if (onlyAtOnce(type)) {
            throw new IllegalArgumentException("Type " + type.code() + " carries secret Values or an address and is expanded at once: use requestNow");
        }
        boolean created = store.insert(row(request, type));
        if (created) {
            events.publishEvent(new NotificationsRequested(1));
        }
        return created;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public int requestAll(List<NotificationRequest> requests) {
        List<RequestRow> rows = new ArrayList<>(requests.size());
        for (NotificationRequest r : requests) {
            NotificationTypeDefinition type = check(r);
            if (onlyAtOnce(type)) {
                throw new IllegalArgumentException("Type " + type.code() + " is expanded at once: use requestNow");
            }
            rows.add(row(r, type));
        }
        int created = store.insertAll(rows);
        if (created > 0) {
            events.publishEvent(new NotificationsRequested(created));
        }
        return created;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Recipient> requestNow(NotificationRequest request) {
        NotificationTypeDefinition type = check(request);
        RequestRow row = row(request, type);
        boolean created = store.insert(row);
        UUID id = created ? row.id() : store.requestId(type.code(), request.key()).orElseThrow();
        // the same key again gives the same answer; a request still waiting for the worker is expanded here
        List<Recipient> recipients;
        if (!store.claimRequest(id)) {
            recipients = processor.recipientsOf(id);
        } else if (onlyAtOnce(type)) {
            // design 5.11: the stored texts show the secret as bullets; the dispatcher sends the real text after the commit, from memory only
            recipients = processor.expand(requests.findById(id).orElseThrow(), masked(request.values()), request.unnamed());
            if (created) {
                requests.flush();
                dispatcher.sendAfterCommit(id, type, request.values(), request.toAddress(), request.unnamed(), request.notBefore());
            }
        } else {
            recipients = processor.expand(requests.findById(id).orElseThrow(), request.values(), false);
        }
        events.publishEvent(new NotificationsRequested(1));
        return recipients;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Instant bookFormerAddressMail() {
        MailBudget.Booking booking = budget.bookInRequest(SocietyContext.require());
        if (booking.retryAt() != null) {
            throw MailBudget.noPlace(clock.instant(), booking.retryAt());
        }
        return booking.sendAfter();
    }

    /** What the worker cannot send, because a part of the message is in no table: a secret Value, or the address of the request (F-025). */
    private static boolean onlyAtOnce(NotificationTypeDefinition type) {
        return type.transientValues() || type.addressFromRequest();
    }

    /** What is stored and shown in the Delivery body instead of a secret (design 5.11). */
    static final String MASK = "\u2022\u2022\u2022\u2022\u2022\u2022";

    private static Map<String, Value> masked(Map<String, Value> values) {
        Map<String, Value> out = new LinkedHashMap<>();
        values.forEach((name, value) -> out.put(name, value instanceof Value.Secret ? Value.text(MASK) : value));
        return out;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, readOnly = true)
    public java.util.Optional<LastRequest> lastRequest(UUID flatId, java.util.Collection<String> types) {
        if (types.isEmpty()) {
            return java.util.Optional.empty();
        }
        return requests.findLastReached(flatId, types, org.springframework.data.domain.PageRequest.of(0, 1)).stream().findFirst()
                .map(r -> new LastRequest(r.getCreatedAt(), r.getRecipientCount()));
    }


    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public java.util.List<PreviewRecipient> preview(NotificationRequest request) {
        return processor.preview(check(request), request);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public java.util.Map<UUID, Instant> recentRequests(java.util.Collection<UUID> flatIds, java.util.Collection<String> types, Instant since) {
        java.util.Map<UUID, Instant> out = new java.util.HashMap<>();
        if (flatIds.isEmpty() || types.isEmpty()) {
            return out;
        }
        for (var row : requests.findRecentPerFlat(flatIds, types, since)) {
            out.put(row.getFlatId(), row.getAt());
        }
        return out;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public java.util.Optional<LastRequest> find(String type, String key) {
        return requests.findByTypeAndRequestKey(type, key).map(r -> new LastRequest(r.getCreatedAt(), r.getRecipientCount() == null ? 0 : r.getRecipientCount()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<MailOutcome> mailOutcomes(String type, String key) {
        return requests.findByTypeAndRequestKey(type, key).stream().flatMap(r -> notifications.findByRequestId(r.getId()).stream())
                .flatMap(n -> deliveries.findByNotificationId(n.getId()).stream()).filter(d -> d.getChannel() == Channel.EMAIL)
                .map(d -> new MailOutcome(d.getStatus() == DeliveryStatus.SENT, d.getStatus() == DeliveryStatus.QUEUED,
                        d.getStatus() == DeliveryStatus.QUEUED ? reasonOfLastTry(d.getId()) : d.getReason())).toList();
    }

    private DeliveryReason reasonOfLastTry(UUID delivery) {
        List<DeliveryAttempt> tries = attempts.findByDeliveryIdInOrderByStartedAtAsc(List.of(delivery));
        return tries.isEmpty() ? null : tries.getLast().getReason();
    }

    @Override
    public String previewText(String type, String language, Map<String, Value> values) {
        NotificationRequest.Builder b = NotificationRequest.of(type).key("preview").recipients(com.hsp.notification.api.RecipientRule.persons(UUID.randomUUID()));
        values.forEach(b::value);
        return processor.previewText(check(b.build()), language, values);
    }

    @Override
    public ReminderSettings reminderSettings() {
        var s = societySettings.get();
        return new ReminderSettings(s.autoDuesReminders(), s.dueSoonDays(), s.overdueRepeatDays());
    }

    /** The type exists, the Values fit its Placeholders, secrets only where allowed, the Priority is the type's (design 5.2 step 1). */
    NotificationTypeDefinition check(NotificationRequest r) {
        NotificationTypeDefinition type = catalogue.type(r.type());
        for (var e : r.values().entrySet()) {
            if (!type.placeholders().contains(e.getKey())) {
                throw new IllegalArgumentException("Type " + type.code() + " has no Placeholder " + e.getKey());
            }
            if (e.getValue() instanceof Value.Secret && !type.transientValues()) {
                throw new IllegalArgumentException("Type " + type.code() + " does not accept secret Values");
            }
        }
        if (type.addressFromRequest() != (r.toAddress() != null)) {
            throw new IllegalArgumentException("Type " + type.code() + (type.addressFromRequest() ? " needs" : " does not accept") + " an address in the request");
        }
        if (r.unnamed() && !onlyAtOnce(type)) {
            throw new IllegalArgumentException("Type " + type.code() + " is expanded later, and nothing would remember that its texts name nobody");
        }
        if (r.priority() != null && r.priority() != type.priority() && !type.priorityFromRequest()) {
            throw new IllegalArgumentException("Type " + type.code() + " is always " + type.priority());
        }
        return type;
    }

    RequestRow row(NotificationRequest r, NotificationTypeDefinition type) {
        Instant now = clock.instant();
        Priority priority = r.priority() != null ? r.priority() : type.priority();
        return new RequestRow(UUID.randomUUID(), SocietyContext.require(), now, AuditLog.currentActor(), type.code(), r.key(), priority,
                r.source() == null ? null : r.source().kind(), r.source() == null ? null : r.source().id(), r.flatId(),
                codec.ruleJson(r.recipients()), codec.valuesJson(r.values()), type.transientValues(),
                r.notBefore() != null ? r.notBefore() : now, r.requestedBy());
    }
}
