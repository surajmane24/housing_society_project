package com.hsp.notification.service;

import com.hsp.common.audit.AuditLog;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.NotificationCategory;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.NotificationTypeDefinition;
import com.hsp.notification.api.Recipient;
import com.hsp.notification.api.Source;
import com.hsp.notification.api.Value;
import com.hsp.notification.config.NotificationProperties;
import com.hsp.notification.entity.Delivery;
import com.hsp.notification.entity.InboxItem;
import com.hsp.notification.entity.Notification;
import com.hsp.notification.entity.NotificationRequestRecord;
import com.hsp.notification.entity.RequestStatus;
import com.hsp.notification.repository.DeliveryRepository;
import com.hsp.notification.repository.InboxItemRepository;
import com.hsp.notification.repository.NotificationRepository;
import com.hsp.notification.repository.NotificationRequestRepository;
import com.hsp.notification.store.NotificationStore;
import com.hsp.notification.template.TemplateException;
import com.hsp.notification.template.TemplateRenderer;
import com.hsp.notification.template.TemplateRenderer.Rendered;
import com.hsp.people.service.NotificationContacts;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Design 5.2 steps 4 and 5: turns PENDING Notification requests into Notifications, Inbox items and Deliveries. The worker claims up
 * to 50 due requests with {@code SKIP LOCKED} and expands them in one transaction; when that fails, each is tried alone and the one
 * that fails is FAILED {@code INTERNAL_ERROR} in its own transaction. A Template error fails only its request (FAILED
 * {@code TEMPLATE_ERROR}, nothing created, AC-1.4). Logs name type, Source and request id only, never a text or a person (AC-18.3).
 * Runs with the society set (worker: {@code SocietyContext.runAs}; {@code requestNow}: the caller's transaction).
 */
@Component
public class NotificationProcessor {

    private static final Logger log = LoggerFactory.getLogger(NotificationProcessor.class);

    public static final String TEMPLATE_ERROR = "TEMPLATE_ERROR";
    public static final String INTERNAL_ERROR = "INTERNAL_ERROR";
    public static final String UNKNOWN_TYPE = "UNKNOWN_TYPE";

    private final NotificationStore store;
    private final NotificationRequestRepository requests;
    private final NotificationRepository notifications;
    private final InboxItemRepository inbox;
    private final DeliveryRepository deliveries;
    private final NotificationCatalogue catalogue;
    private final RequestCodec codec;
    private final RecipientFinder finder;
    private final TemplateRenderer renderer;
    private final ChannelPlanner planner;
    private final NotificationContacts contacts;
    private final NotificationProperties properties;
    private final TransactionTemplate tx;
    private final Clock clock;

    public NotificationProcessor(NotificationStore store, NotificationRequestRepository requests, NotificationRepository notifications,
            InboxItemRepository inbox, DeliveryRepository deliveries, NotificationCatalogue catalogue, RequestCodec codec, RecipientFinder finder,
            TemplateRenderer renderer, ChannelPlanner planner, NotificationContacts contacts, NotificationProperties properties,
            PlatformTransactionManager transactions, Clock clock) {
        this.store = store;
        this.requests = requests;
        this.notifications = notifications;
        this.inbox = inbox;
        this.deliveries = deliveries;
        this.catalogue = catalogue;
        this.codec = codec;
        this.finder = finder;
        this.renderer = renderer;
        this.planner = planner;
        this.contacts = contacts;
        this.properties = properties;
        this.tx = new TransactionTemplate(transactions);
        this.clock = clock;
    }

    /** One round for the society of this thread: due requests in batches until none is left; the number processed. */
    public int processDue() {
        int total = 0;
        while (true) {
            int n = processBatch();
            total += n;
            if (n < properties.requestBatch()) {
                return total;
            }
        }
    }

    private int processBatch() {
        AtomicReference<List<UUID>> claimed = new AtomicReference<>(List.of());
        try {
            Integer n = tx.execute(s -> {
                List<UUID> ids = store.claimRequests(clock.instant(), properties.requestBatch());
                claimed.set(ids);
                ids.forEach(this::processClaimed);
                return ids.size();
            });
            return n == null ? 0 : n;
        } catch (RuntimeException e) {
            log.warn("Notification batch of {} requests failed ({}); processing them one by one", claimed.get().size(), e.getClass().getSimpleName());
        }
        for (UUID id : claimed.get()) {
            try {
                tx.executeWithoutResult(s -> {
                    if (store.claimRequest(id)) {
                        processClaimed(id);
                    }
                });
            } catch (RuntimeException e) {
                log.error("Notification request {} failed: {}", id, e.getClass().getSimpleName());
                tx.executeWithoutResult(s -> store.markRequestFailed(id, INTERNAL_ERROR, clock.instant(), AuditLog.currentActor()));
            }
        }
        return claimed.get().size();
    }

    /** Expands one claimed (locked) request in the current transaction. */
    void processClaimed(UUID id) {
        NotificationRequestRecord r = requests.findById(id).orElseThrow();
        if (r.getStatus() != RequestStatus.PENDING) {
            return;
        }
        if (!catalogue.isType(r.getType())) {
            deferUnknown(r);
            return;
        }
        Map<String, Value> values;
        try {
            codec.rule(r.getRecipientRule());
            values = codec.values(r.getPlaceholderValues());
        } catch (UnknownKindException e) {
            deferUnknown(r);
            return;
        }
        expand(r, values);
    }

    /** Ruling 4b: after 5 min, 15 min, 1 h, then every 4 h, counted from {@code created_at}; FAILED {@code UNKNOWN_TYPE} after 24 h. */
    static final Duration UNKNOWN_GIVE_UP = Duration.ofHours(24);

    /**
     * Manager ruling 4b (SEC-2): a request this server cannot understand (type, Recipient rule kind, Value kind of a newer version) stays
     * PENDING and is looked at again later, so a newer server of a rolling deployment can take it; {@code not_before} moves on every
     * round (the worker never spins on it). After 24 h it is FAILED {@code UNKNOWN_TYPE} and keeps its Values (README runbook: an
     * operator may set it back to PENDING). One log line per round, id and type only.
     */
    void deferUnknown(NotificationRequestRecord r) {
        Instant now = clock.instant();
        Duration age = Duration.between(r.getCreatedAt(), now);
        if (age.compareTo(UNKNOWN_GIVE_UP) >= 0) {
            log.error("Notification request {} of type {} is still not understood after 24 hours: FAILED {}", r.getId(), r.getType(), UNKNOWN_TYPE);
            r.markFailed(UNKNOWN_TYPE, now);
            return;
        }
        Instant next = now.plus(unknownStep(age));
        Instant last = r.getCreatedAt().plus(UNKNOWN_GIVE_UP);
        if (next.isAfter(last)) {
            next = last;
        }
        r.deferUntil(next);
        log.warn("Notification request {} of type {} is not understood by this server (newer version?); next look at {}", r.getId(), r.getType(), next);
    }

    /** The wait after a round at this age of the request: 5 min, 15 min, 1 h, then 4 h. */
    static Duration unknownStep(Duration age) {
        if (age.compareTo(Duration.ofMinutes(5)) < 0) {
            return Duration.ofMinutes(5);
        }
        if (age.compareTo(Duration.ofMinutes(20)) < 0) {
            return Duration.ofMinutes(15);
        }
        if (age.compareTo(Duration.ofMinutes(80)) < 0) {
            return Duration.ofHours(1);
        }
        return Duration.ofHours(4);
    }

    /**
     * Step 4: Recipients, texts, Notifications, Inbox items and Deliveries of one request, in the current transaction. All texts are
     * rendered before anything is written, so a Template error leaves nothing but the FAILED request. Returns the Recipients.
     */
    public List<Recipient> expand(NotificationRequestRecord r, Map<String, Value> values) {
        NotificationTypeDefinition type = catalogue.type(r.getType());
        NotificationCategory category = catalogue.category(type.category());
        Source source = r.getSourceKind() == null ? null : Source.of(r.getSourceKind(), r.getSourceId());
        List<Recipient> recipients = finder.find(type, codec.rule(r.getRecipientRule()), r.getFlatId(), source, values);
        List<Rendered> texts = new ArrayList<>(recipients.size());
        Set<String> cleaned = new LinkedHashSet<>();
        try {
            for (Recipient recipient : recipients) {
                Map<String, Value> own = new HashMap<>(values);
                own.putAll(recipient.values());
                Rendered rendered = renderer.render(type, recipient.language(), own);
                cleaned.addAll(rendered.cleanedPlaceholders());
                texts.add(rendered);
            }
        } catch (TemplateException e) {
            log.error("Notification request {} failed: template error, type {}, source {} {}", r.getId(), r.getType(), r.getSourceKind(),
                    r.getSourceId());
            r.markFailed(TEMPLATE_ERROR, clock.instant());
            return List.of();
        }
        // AC-3.5: one warning per changed Placeholder and request, without the text
        for (String placeholder : cleaned) {
            log.warn("Notification request {} type {}: the Value of {} had characters that were removed", r.getId(), r.getType(), placeholder);
        }
        Instant now = clock.instant();
        Instant at = r.getNotBefore().isAfter(now) ? r.getNotBefore() : now;
        ChannelPlanner.Switches switches = planner.switches(category.code(), recipients.stream().map(Recipient::memberId).toList());
        List<InboxItem> items = new ArrayList<>();
        List<Delivery> outgoing = new ArrayList<>();
        for (int i = 0; i < recipients.size(); i++) {
            Recipient recipient = recipients.get(i);
            Rendered t = texts.get(i);
            Notification n = notifications.save(new Notification(r.getId(), type.code(), category.code(), r.getPriority(), recipient.memberId(),
                    r.getFlatId(), r.getSourceKind(), r.getSourceId(), t.language(), first(t.inAppTitle(), t.emailSubject(), t.pushTitle()),
                    first(t.inAppBody(), t.emailBody(), t.pushBody()), recipient.relations()));
            if (type.hasInbox()) {
                items.add(new InboxItem(n));
            }
            for (Channel channel : type.externalChannels()) {
                ChannelPlanner.Plan plan = planner.plan(channel, category, r.getPriority(), recipient, switches, at);
                String title = channel == Channel.PUSH ? t.pushTitle() : channel == Channel.EMAIL ? t.emailSubject() : null;
                String body = channel == Channel.PUSH ? t.pushBody() : channel == Channel.EMAIL ? t.emailBody() : null;
                outgoing.add(plan.status().isWaiting() ? Delivery.waiting(n, channel, plan.status(), title, body, null, plan.nextAttemptAt())
                        : Delivery.skipped(n, channel, plan.reason(), title, body, now));
            }
        }
        inbox.saveAll(items);
        deliveries.saveAll(outgoing);
        r.markDone(recipients.size(), now);
        return recipients;
    }

    /**
     * Design 5.2 without writing (S-40, AC-14.2): the Recipients of the rule after the society switches and the audience, and per external
     * Channel the plan the expansion would make now. A Held push (quiet hours) will be sent.
     */
    public List<NotificationService.PreviewRecipient> preview(NotificationTypeDefinition type, NotificationRequest request) {
        NotificationCategory category = catalogue.category(type.category());
        List<Recipient> recipients = finder.find(type, request.recipients(), request.flatId(), request.source(), request.values());
        ChannelPlanner.Switches switches = planner.switches(category.code(), recipients.stream().map(Recipient::memberId).toList());
        Instant now = clock.instant();
        List<NotificationService.PreviewRecipient> out = new ArrayList<>();
        for (Recipient recipient : recipients) {
            Map<Channel, NotificationService.ChannelPreview> channels = new java.util.EnumMap<>(Channel.class);
            for (Channel channel : type.externalChannels()) {
                ChannelPlanner.Plan plan = planner.plan(channel, category, type.priority(), recipient, switches, now);
                channels.put(channel, new NotificationService.ChannelPreview(plan.status().isWaiting(), plan.reason() == null ? null : plan.reason().name()));
            }
            out.add(new NotificationService.PreviewRecipient(recipient.memberId(), recipient.name(), recipient.relations(), channels));
        }
        return out;
    }

    /** The body a Recipient of this language would get (in-app, else e-mail), rendered by the same Templates; nothing is written. */
    public String previewText(NotificationTypeDefinition type, String language, Map<String, Value> values) {
        Rendered t = renderer.render(type, language, values);
        return t.inAppBody() != null ? t.inAppBody() : t.emailBody();
    }

    /** The Recipients of an already processed request (the same answer for the same key, design 5.2 step 3). */
    public List<Recipient> recipientsOf(UUID requestId) {
        List<UUID> members = notifications.findByRequestId(requestId).stream().map(Notification::getRecipientMemberId).toList();
        var facts = contacts.contacts(members);
        return members.stream().map(facts::get).filter(f -> f != null)
                .map(f -> new Recipient(f.memberId(), f.personId(), f.name(), f.language(), f.emailConfirmed(), Map.of())).toList();
    }

    private static String first(String... texts) {
        for (String t : texts) {
            if (t != null) {
                return t;
            }
        }
        return "";
    }
}
