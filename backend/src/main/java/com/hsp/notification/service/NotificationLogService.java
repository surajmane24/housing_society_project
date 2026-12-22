package com.hsp.notification.service;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.time.BusinessTime;
import com.hsp.flat.service.FlatRecipients;
import com.hsp.notification.api.Categories;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.api.DeliveryStatus;
import com.hsp.notification.dto.NotificationLogDetails;
import com.hsp.notification.dto.NotificationLogDetails.NotificationLogAttempt;
import com.hsp.notification.dto.NotificationLogDetails.NotificationLogDeliveryDetails;
import com.hsp.notification.dto.NotificationLogItem;
import com.hsp.notification.dto.NotificationLogItem.NotificationLogDelivery;
import com.hsp.notification.dto.NotificationLogPage;
import com.hsp.notification.entity.Delivery;
import com.hsp.notification.entity.DeliveryAttempt;
import com.hsp.notification.entity.Notification;
import com.hsp.notification.repository.DeliveryAttemptRepository;
import com.hsp.notification.repository.DeliveryRepository;
import com.hsp.notification.repository.NotificationRepository;
import com.hsp.people.service.NotificationContacts;
import com.hsp.people.service.NotificationContacts.ContactFacts;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * US-13, design 5.12 (N15, N16): the log of the society's Notifications for the committee. The Society Admin sees every Category
 * ({@code NOTIFICATION_LOG_VIEW_ALL}); the Treasurer only "Bills and payments" and "Committee alerts" (AC-13.2, R-9). The window is
 * the last 90 days (AC-13.5). A row of another society, older than 90 days or of a Category the caller may not see is 404 (N16)
 * or simply absent (N15). Texts are those as sent, a secret code is shown as dots, e-mail addresses are the masked form the Delivery
 * stores, and no registration token is ever read (AC-13.4).
 */
@Service
public class NotificationLogService {

    /** Kept in step with the 90-day purge of the notification tables (Q12). */
    static final Duration WINDOW = Duration.ofDays(90);
    static final int MAX_RANGE_DAYS = 92;
    /** Without {@code NOTIFICATION_LOG_VIEW_ALL}: money and committee Categories only (D-15). */
    static final Set<String> MONEY_AND_COMMITTEE = Set.of(Categories.BILLS_PAYMENTS, Categories.COMMITTEE_ALERTS);
    private static final Pattern CODE = Pattern.compile("^[A-Z][A-Z0-9_]{1,39}$");
    private static final Pattern SIX_DIGITS = Pattern.compile("(?<![0-9])[0-9]{6}(?![0-9])");
    private static final String DOTS = "••••••";

    /** The filters of N15, as the controller parsed them. {@code from} and {@code to} are IST dates, both included. */
    public record Filters(String type, String category, String status, UUID flatId, LocalDate from, LocalDate to, String search) {}

    private final NotificationRepository notifications;
    private final DeliveryRepository deliveries;
    private final DeliveryAttemptRepository attempts;
    private final NotificationCatalogue catalogue;
    private final NotificationContacts contacts;
    private final FlatRecipients flats;
    private final Clock clock;

    public NotificationLogService(NotificationRepository notifications, DeliveryRepository deliveries, DeliveryAttemptRepository attempts,
            NotificationCatalogue catalogue, NotificationContacts contacts, FlatRecipients flats, Clock clock) {
        this.notifications = notifications;
        this.deliveries = deliveries;
        this.attempts = attempts;
        this.catalogue = catalogue;
        this.contacts = contacts;
        this.flats = flats;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public NotificationLogPage list(CurrentUser caller, Filters f, PageQuery page) {
        String type = known(f.type(), catalogue::isType, "type");
        String category = known(f.category(), catalogue::isCategory, "category");
        String status = status(f.status());
        Instant since = clock.instant().minus(WINDOW);
        Instant from = since;
        Instant to = clock.instant().plus(Duration.ofDays(1));
        if (f.from() != null || f.to() != null) {
            if (f.from() != null && f.to() != null && (f.from().isAfter(f.to()) || ChronoUnit.DAYS.between(f.from(), f.to()) > MAX_RANGE_DAYS)) {
                throw new HspException(ErrorCode.BAD_REQUEST, "The date range is empty or longer than " + MAX_RANGE_DAYS + " days");
            }
            if (f.from() != null) {
                from = f.from().atStartOfDay(BusinessTime.ASIA_KOLKATA).toInstant();
            }
            if (f.to() != null) {
                to = f.to().plusDays(1).atStartOfDay(BusinessTime.ASIA_KOLKATA).toInstant();
            }
        }
        boolean all = seesAll(caller);
        Set<String> allowed = allowed(caller);
        boolean anyMember = f.search() == null || f.search().isBlank();
        Set<UUID> members = anyMember ? Set.of(SocietyContext.NO_SOCIETY) : contacts.memberIdsByName(f.search());
        if (!anyMember && members.isEmpty()) {
            return new NotificationLogPage(List.of(), page.page(), page.size(), 0);
        }
        if (category != null && !all && !allowed.contains(category)) {
            // a Category the caller may not see: nothing, as if there were none (design 3.1)
            return new NotificationLogPage(List.of(), page.page(), page.size(), 0);
        }
        Page<Notification> found = notifications.findLog(since, from, to, all, allowed, type == null ? "" : type, category == null ? "" : category,
                f.flatId() == null, f.flatId() == null ? SocietyContext.NO_SOCIETY : f.flatId(), anyMember, members, status == null ? "" : status,
                PageRequest.of(page.page(), page.size()));
        List<Notification> rows = found.getContent();
        Map<UUID, ContactFacts> people = contacts.contacts(rows.stream().map(Notification::getRecipientMemberId).distinct().toList());
        Map<UUID, String> labels = flats.labels(rows.stream().map(Notification::getFlatId).filter(Objects::nonNull).distinct().toList());
        Map<UUID, List<Delivery>> byNotification = deliveries.findByNotificationIdIn(rows.stream().map(Notification::getId).toList()).stream()
                .collect(Collectors.groupingBy(Delivery::getNotificationId));
        List<NotificationLogItem> items = new ArrayList<>(rows.size());
        for (Notification n : rows) {
            items.add(new NotificationLogItem(n.getId(), n.getCreatedAt(), n.getType(), n.getCategory(), n.getFlatId(), labels.get(n.getFlatId()),
                    name(people.get(n.getRecipientMemberId())), channels(n, byNotification.getOrDefault(n.getId(), List.of()))));
        }
        return new NotificationLogPage(items, found.getNumber(), found.getSize(), found.getTotalElements());
    }

    @Transactional(readOnly = true)
    public NotificationLogDetails get(CurrentUser caller, UUID id) {
        Notification n = notifications.findInLog(id, clock.instant().minus(WINDOW), seesAll(caller), allowed(caller))
                .orElseThrow(() -> new NotFoundException("Notification not found"));
        List<Delivery> rows = deliveries.findByNotificationId(n.getId());
        Map<UUID, List<DeliveryAttempt>> attemptsOf = attempts.findByDeliveryIdInOrderByStartedAtAsc(rows.stream().map(Delivery::getId).toList())
                .stream().collect(Collectors.groupingBy(DeliveryAttempt::getDeliveryId));
        boolean secret = catalogue.isType(n.getType()) && catalogue.type(n.getType()).transientValues();
        List<NotificationLogDeliveryDetails> out = new ArrayList<>();
        boolean hasInbox = !catalogue.isType(n.getType()) || catalogue.type(n.getType()).hasInbox();
        out.add(hasInbox
                ? new NotificationLogDeliveryDetails(Channel.IN_APP, DeliveryStatus.SENT, null, mask(n.getTitle(), secret), mask(n.getBody(), secret), null, List.of())
                : new NotificationLogDeliveryDetails(Channel.IN_APP, DeliveryStatus.SKIPPED, DeliveryReason.NO_INBOX, null, null, null, List.of()));
        rows.stream().sorted(Comparator.comparing(d -> d.getChannel().ordinal())).forEach(d -> out.add(new NotificationLogDeliveryDetails(d.getChannel(),
                d.getStatus(), d.getReason(), mask(d.getTitle(), secret), mask(d.getBody(), secret), maskAddress(d.getAddressMasked()),
                attemptsOf.getOrDefault(d.getId(), List.of()).stream()
                        .map(a -> new NotificationLogAttempt(a.getStartedAt(), a.getResult() == null ? null : a.getResult().name(), a.getReason())).toList())));
        ContactFacts person = contacts.contacts(List.of(n.getRecipientMemberId())).get(n.getRecipientMemberId());
        String label = n.getFlatId() == null ? null : flats.labels(List.of(n.getFlatId())).get(n.getFlatId());
        return new NotificationLogDetails(n.getId(), n.getCreatedAt(), n.getType(), n.getCategory(), n.getFlatId(), label, name(person), mask(n.getTitle(), secret),
                mask(n.getBody(), secret), out);
    }

    /** The Society Admin (`NOTIFICATION_LOG_VIEW_ALL`) sees every Category, also one a later feature adds. */
    private static boolean seesAll(CurrentUser caller) {
        return caller.can(Permission.NOTIFICATION_LOG_VIEW_ALL);
    }

    /** Without the `_ALL` permission: money and committee alerts only. */
    private static Set<String> allowed(CurrentUser caller) {
        return MONEY_AND_COMMITTEE;
    }

    /** The row's Channels as the log shows them: the inbox first (always Sent, or "no inbox" for an e-mail-only type), then the others. */
    private List<NotificationLogDelivery> channels(Notification n, List<Delivery> rows) {
        List<NotificationLogDelivery> out = new ArrayList<>();
        boolean hasInbox = !catalogue.isType(n.getType()) || catalogue.type(n.getType()).hasInbox();
        out.add(hasInbox ? new NotificationLogDelivery(Channel.IN_APP, DeliveryStatus.SENT, null)
                : new NotificationLogDelivery(Channel.IN_APP, DeliveryStatus.SKIPPED, DeliveryReason.NO_INBOX));
        Map<Channel, Delivery> byChannel = new EnumMap<>(Channel.class);
        rows.forEach(d -> byChannel.put(d.getChannel(), d));
        byChannel.values().forEach(d -> out.add(new NotificationLogDelivery(d.getChannel(), d.getStatus(), d.getReason())));
        return out;
    }

    private static String name(ContactFacts f) {
        return f == null ? "" : f.name();
    }

    /** A secret code (a run of six digits in a text of a type with secret Values) is never shown, even if a text kept it. */
    static String mask(String text, boolean secretType) {
        return text == null || !secretType ? text : SIX_DIGITS.matcher(text).replaceAll(DOTS);
    }

    private static final Pattern MASKED = Pattern.compile("^.\\*\\*\\*@[^@]+$");

    /** The stored address is already masked ({@code a***@gmail.com}); a full one that got in by mistake is masked again (AC-13.4). */
    static String maskAddress(String stored) {
        if (stored == null || stored.isBlank() || MASKED.matcher(stored).matches()) {
            return stored;
        }
        int at = stored.lastIndexOf('@');
        return at <= 0 ? "***" : stored.substring(0, stored.offsetByCodePoints(0, 1)) + "***" + stored.substring(at);
    }

    private static String known(String value, java.util.function.Predicate<String> known, String what) {
        if (value == null || value.isBlank()) {
            return null;
        }
        if (!CODE.matcher(value).matches() || !known.test(value)) {
            throw new HspException(ErrorCode.BAD_REQUEST, "Unknown " + what + " in the log filter");
        }
        return value;
    }

    private static String status(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return DeliveryStatus.valueOf(value).name();
        } catch (IllegalArgumentException e) {
            throw new HspException(ErrorCode.BAD_REQUEST, "Unknown status in the log filter");
        }
    }

}
