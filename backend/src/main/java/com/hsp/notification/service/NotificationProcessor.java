package com.hsp.notification.service;

import com.hsp.common.audit.AuditLog;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.NotificationCategory;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.NotificationTypeDefinition;
import com.hsp.notification.api.Recipient;
import com.hsp.notification.api.Source;
import com.hsp.notification.api.Value;
import com.hsp.notification.config.NotificationProperties;
import com.hsp.notification.entity.Notification;
import com.hsp.notification.entity.NotificationRequestRecord;
import com.hsp.notification.entity.RequestStatus;
import com.hsp.notification.repository.NotificationRepository;
import com.hsp.notification.repository.NotificationRequestRepository;
import com.hsp.notification.store.NotificationStore;
import com.hsp.notification.store.NotificationStore.DeliveryRow;
import com.hsp.notification.store.NotificationStore.ExpansionRows;
import com.hsp.notification.store.NotificationStore.InboxRow;
import com.hsp.notification.store.NotificationStore.NotificationRow;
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
            NotificationCatalogue catalogue, RequestCodec codec, RecipientFinder finder,
            TemplateRenderer renderer, ChannelPlanner planner, NotificationContacts contacts, NotificationProperties properties,
            PlatformTransactionManager transactions, Clock clock) {
        this.store = store;
        this.requests = requests;
        this.notifications = notifications;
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
                expandClaimed(ids);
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
                        expandClaimed(List.of(id));
                    }
                });
            } catch (RuntimeException e) {
                log.error("Notification request {} failed: {}", id, e.getClass().getSimpleName());
                tx.executeWithoutResult(s -> store.markRequestFailed(id, INTERNAL_ERROR, clock.instant(), AuditLog.currentActor()));
            }
        }
        return claimed.get().size();
    }

    /**
     * BUG-6 (AC-1.6: about 6,000 Recipients in the inbox within a minute): expands claimed (locked) requests in the worker's own
     * transaction at a lower cost per request and Recipient, writing the same rows as one request after the other did: the requests
     * are loaded with one query, the Recipients of all of them are found together ({@link RecipientFinder#findAll}), the Preferences
     * are read once per Category, and the Notifications, Inbox items and Deliveries are written at the end with one statement per
     * table ({@link NotificationStore#insertExpansion}). A failure anywhere fails the whole batch, which is then tried one by one, as
     * before. Never in a caller's transaction except one request through {@link #expand(NotificationRequestRecord, Map, boolean)} (trap 1).
     */
    private void expandClaimed(List<UUID> ids) {
        if (ids.isEmpty()) {
            return;
        }
        Map<UUID, NotificationRequestRecord> loaded = new HashMap<>();
        requests.findAllById(ids).forEach(r -> loaded.put(r.getId(), r));
        List<Claimed> work = new ArrayList<>();
        for (UUID id : ids) {
            NotificationRequestRecord r = loaded.get(id);
            if (r == null) {
                throw new java.util.NoSuchElementException("Notification request " + id + " not found");
            }
            Map<String, Value> values = readable(r);
            if (values != null) {
                work.add(new Claimed(r, values, false));
            }
        }
        ExpansionRows rows = new ExpansionRows();
        expandAll(work, rows);
        store.insertExpansion(rows);
    }

    /** A claimed request and its Values, ready to expand. */
    private record Claimed(NotificationRequestRecord request, Map<String, Value> values, boolean unnamed) {}

    /**
     * What the texts of one Recipient of a request depend on besides the request's type: his language as stored and every Value he gets
     * (the request's merged with his own, compared by content). Equal keys give equal texts; the map is never changed after it is put.
     */
    record RenderKey(String language, Map<String, Value> values) {}

    /** The Values of a claimed PENDING request this server understands; null when there is nothing to expand (ruling 4b: deferred). */
    private Map<String, Value> readable(NotificationRequestRecord r) {
        if (r.getStatus() != RequestStatus.PENDING) {
            return null;
        }
        if (!catalogue.isType(r.getType())) {
            deferUnknown(r);
            return null;
        }
        try {
            codec.rule(r.getRecipientRule());
            return codec.values(r.getPlaceholderValues());
        } catch (UnknownKindException e) {
            deferUnknown(r);
            return null;
        }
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
    public List<Recipient> expand(NotificationRequestRecord r, Map<String, Value> values, boolean unnamed) {
        ExpansionRows rows = new ExpansionRows();
        List<Recipient> recipients = expandAll(List.of(new Claimed(r, values, unnamed)), rows).getFirst();
        store.insertExpansion(rows);
        return recipients;
    }

    /**
     * Step 4 for several requests (BUG-6): the Recipients of all from {@link RecipientFinder#findAll}, the Preferences once per
     * Category for all their Recipients ({@code Switches} are looked up per member, so each request gets the same answer as alone),
     * then each request on its own as before. The Notifications, Inbox items and Deliveries are added to {@code rows} and written by
     * the caller: the columns and values the entities wrote, the society of the transaction, the audit actor and the Clock's time.
     */
    private List<List<Recipient>> expandAll(List<Claimed> work, ExpansionRows rows) {
        List<RecipientFinder.Query> queries = new ArrayList<>(work.size());
        for (Claimed c : work) {
            NotificationRequestRecord r = c.request();
            Source source = r.getSourceKind() == null ? null : Source.of(r.getSourceKind(), r.getSourceId());
            queries.add(new RecipientFinder.Query(catalogue.type(r.getType()), codec.rule(r.getRecipientRule()), r.getFlatId(), source, c.values()));
        }
        List<List<Recipient>> found = finder.findAll(queries);
        Map<String, Set<UUID>> membersByCategory = new java.util.LinkedHashMap<>();
        for (int i = 0; i < work.size(); i++) {
            String category = catalogue.category(queries.get(i).type().category()).code();
            Set<UUID> members = membersByCategory.computeIfAbsent(category, k -> new LinkedHashSet<>());
            found.get(i).forEach(recipient -> members.add(recipient.memberId()));
        }
        Map<String, ChannelPlanner.Switches> switches = new HashMap<>();
        membersByCategory.forEach((category, members) -> switches.put(category, planner.switches(category, members)));
        List<List<Recipient>> out = new ArrayList<>(work.size());
        for (int i = 0; i < work.size(); i++) {
            out.add(expandOne(work.get(i), queries.get(i).type(), found.get(i), switches, rows));
        }
        return out;
    }

    /** One request: texts (all rendered before anything is added), then its rows; a Template error fails only this request. */
    private List<Recipient> expandOne(Claimed c, NotificationTypeDefinition type, List<Recipient> recipients, Map<String, ChannelPlanner.Switches> planned,
            ExpansionRows rows) {
        NotificationRequestRecord r = c.request();
        Map<String, Value> values = c.values();
        NotificationCategory category = catalogue.category(type.category());
        List<Rendered> texts = new ArrayList<>(recipients.size());
        Set<String> cleaned = new LinkedHashSet<>();
        // BUG-7 / B-047: each Template set is rendered once per distinct (language, Values) of this request; Recipients with the same
        // language and the same Values (the request's merged with their own) get the same texts. Only inside this request: never
        // shared with another request, flat or society of the batch.
        Map<RenderKey, Rendered> renderedOnce = new HashMap<>();
        try {
            for (Recipient recipient : recipients) {
                Map<String, Value> own = new HashMap<>(values);
                own.putAll(recipient.values());
                RenderKey key = new RenderKey(recipient.language(), own);
                Rendered rendered = renderedOnce.get(key);
                if (rendered == null) {
                    rendered = renderer.render(type, recipient.language(), own, c.unnamed());
                    renderedOnce.put(key, rendered);
                }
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
        ChannelPlanner.Switches switches = planned.get(category.code());
        UUID society = SocietyContext.require();
        String actor = AuditLog.currentActor();
        List<NotificationRow> made = new ArrayList<>(recipients.size());
        for (int i = 0; i < recipients.size(); i++) {
            Recipient recipient = recipients.get(i);
            Rendered t = texts.get(i);
            NotificationRow n = new NotificationRow(UUID.randomUUID(), society, clock.instant(), actor, r.getId(), type.code(), category.code(),
                    r.getPriority(), recipient.memberId(), r.getFlatId(), r.getSourceKind(), r.getSourceId(), t.language(),
                    first(t.inAppTitle(), t.emailSubject(), t.pushTitle()), first(t.inAppBody(), t.emailBody(), t.pushBody()),
                    Notification.relationsText(recipient.relations()));
            rows.add(n);
            made.add(n);
        }
        // Inbox items and Deliveries carry the time they are made, after the Notifications (as the entities did)
        Instant saved = clock.instant();
        for (int i = 0; i < recipients.size(); i++) {
            Recipient recipient = recipients.get(i);
            Rendered t = texts.get(i);
            NotificationRow n = made.get(i);
            if (type.hasInbox()) {
                rows.add(new InboxRow(UUID.randomUUID(), society, saved, actor, n.id(), n.recipientMemberId(), n.type(), n.category(), n.flatId(),
                        n.sourceKind(), n.sourceId(), n.title(), n.body(), n.audienceRelations()));
            }
            for (Channel channel : type.externalChannels()) {
                ChannelPlanner.Plan plan = planner.plan(channel, category, r.getPriority(), recipient, switches, at);
                String title = channel == Channel.PUSH ? t.pushTitle() : channel == Channel.EMAIL ? t.emailSubject() : null;
                String body = channel == Channel.PUSH ? t.pushBody() : channel == Channel.EMAIL ? t.emailBody() : null;
                boolean waiting = plan.status().isWaiting();
                rows.add(new DeliveryRow(UUID.randomUUID(), society, saved, actor, n.id(), n.recipientMemberId(), channel, n.priority(),
                        plan.status(), waiting ? null : plan.reason(), title, body, waiting ? plan.nextAttemptAt() : null, waiting ? null : now));
            }
        }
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
