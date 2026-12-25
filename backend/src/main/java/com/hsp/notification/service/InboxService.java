package com.hsp.notification.service;

import com.hsp.common.audit.AuditLog;
import com.hsp.common.error.HspException;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.flat.service.FlatRecipients;
import com.hsp.notification.api.NotificationCategory;
import com.hsp.notification.api.NotificationReadState;
import com.hsp.notification.api.NotificationSourceAccess;
import com.hsp.notification.api.Source;
import com.hsp.notification.dto.InboxCount;
import com.hsp.notification.dto.InboxItemDetails;
import com.hsp.notification.dto.InboxItemListItem;
import com.hsp.notification.dto.InboxItemPage;
import com.hsp.notification.entity.InboxItem;
import com.hsp.notification.repository.InboxItemRepository;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * US-4, design 5.10: the caller's own inbox (N1 to N5). Always the caller's member id; an item of a flat is visible only while the
 * caller has a current link to it (BR-17, AC-4.7). Another person's item, a hidden item, another society: 404 (AC-4.8). The committee
 * has no way to read another inbox. Also the read state of a Source for the feature that owns it (F-008).
 */
@Service
public class InboxService implements NotificationReadState {

    static final int BODY_START = 120;
    private static final Pattern CODE = Pattern.compile("^[A-Z][A-Z0-9_]{1,39}$");

    private final InboxItemRepository items;
    private final FlatRecipients flats;
    private final NotificationCatalogue catalogue;
    private final Map<String, NotificationSourceAccess> access = new HashMap<>();
    private final Clock clock;

    public InboxService(InboxItemRepository items, FlatRecipients flats, NotificationCatalogue catalogue,
            ObjectProvider<NotificationSourceAccess> accessBeans, Clock clock) {
        this.items = items;
        this.flats = flats;
        this.catalogue = catalogue;
        for (NotificationSourceAccess a : (Iterable<NotificationSourceAccess>) accessBeans.orderedStream()::iterator) {
            for (String kind : a.sourceKinds()) {
                if (access.put(kind, a) != null) {
                    throw new IllegalStateException("Two Source access beans for the Source kind " + kind);
                }
            }
        }
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public InboxItemPage list(CurrentUser me, boolean unreadOnly, String category, PageQuery page) {
        if (category != null && (!CODE.matcher(category).matches() || !catalogue.isCategory(category))) {
            throw new HspException(ErrorCode.BAD_REQUEST, "Unknown notification category in the inbox filter");
        }
        Scope s = scope(me);
        Page<InboxItem> found = items.findVisible(s.member, s.flats, s.bound, s.owner, s.tenant, s.family, unreadOnly, category,
                PageRequest.of(page.page(), page.size()));
        Map<UUID, String> labels = flats.labels(found.getContent().stream().map(InboxItem::getFlatId).filter(Objects::nonNull).toList());
        List<InboxItemListItem> list = found.getContent().stream().map(i -> new InboxItemListItem(i.getId(), i.getType(), i.getCategory(),
                i.getTitle(), bodyStart(i.getBody()), i.getCreatedAt(), i.isRead(), labels.get(i.getFlatId()))).toList();
        return new InboxItemPage(list, found.getNumber(), found.getSize(), found.getTotalElements());
    }

    @Transactional(readOnly = true)
    public InboxCount unreadCount(CurrentUser me) {
        Scope s = scope(me);
        return new InboxCount(items.countUnread(s.member, s.flats, s.bound, s.owner, s.tenant, s.family));
    }

    /** N3: no side effect. */
    @Transactional(readOnly = true)
    public InboxItemDetails get(CurrentUser me, UUID id) {
        return details(me, find(me, id));
    }

    /** N4: idempotent, the first read time stays. */
    @Transactional
    public InboxItemDetails markRead(CurrentUser me, UUID id) {
        InboxItem item = find(me, id);
        item.markRead(clock.instant().truncatedTo(ChronoUnit.MICROS)); // the database keeps microseconds: the same answer every time
        return details(me, item);
    }

    /** N5: only the caller's visible unread items; the number changed. */
    @Transactional
    public InboxCount markAllRead(CurrentUser me) {
        Scope s = scope(me);
        return new InboxCount(items.markAllRead(s.member, s.flats, s.bound, s.owner, s.tenant, s.family, clock.instant(), AuditLog.currentActor()));
    }

    @Override
    @Transactional(readOnly = true)
    public ReadCounts counts(Source source) {
        return new ReadCounts(items.countReadOfSource(source.kind(), source.id()), items.countUnreadOfSource(source.kind(), source.id()));
    }

    @Override
    @Transactional
    public int markRead(UUID memberId, Source source) {
        return items.markReadOfSource(memberId, source.kind(), source.id(), clock.instant().truncatedTo(ChronoUnit.MICROS), AuditLog.currentActor());
    }

    private InboxItem find(CurrentUser me, UUID id) {
        Scope s = scope(me);
        return items.findVisible(id, s.member, s.flats, s.bound, s.owner, s.tenant, s.family)
                .orElseThrow(() -> new NotFoundException("Inbox item not found"));
    }

    /**
     * What the caller may see (the parameters of {@code InboxItemRepository.VISIBLE}): BR-17 the flats of his current links; R-6a the
     * relation-bound Categories and the flats of his current links per relation. No collection is empty (an id / code nothing has).
     */
    private record Scope(UUID member, Collection<UUID> flats, Collection<String> bound, Collection<UUID> owner, Collection<UUID> tenant,
            Collection<UUID> family) {}

    private static final String NO_CATEGORY = "-";

    private Scope scope(CurrentUser me) {
        Map<UUID, Set<LinkRelation>> current = flats.currentRelations(me.memberId());
        List<String> bound = catalogue.categories().stream().filter(NotificationCategory::relationBound).map(NotificationCategory::code).toList();
        return new Scope(me.memberId(), orNone(current.keySet()), bound.isEmpty() ? List.of(NO_CATEGORY) : bound, flatsOf(current, LinkRelation.OWNER),
                flatsOf(current, LinkRelation.TENANT), flatsOf(current, LinkRelation.FAMILY));
    }

    private static Collection<UUID> flatsOf(Map<UUID, Set<LinkRelation>> current, LinkRelation relation) {
        return orNone(current.entrySet().stream().filter(e -> e.getValue().contains(relation)).map(Map.Entry::getKey).toList());
    }

    private static Collection<UUID> orNone(Collection<UUID> ids) {
        return ids.isEmpty() ? Set.of(SocietyContext.NO_SOCIETY) : List.copyOf(ids);
    }

    private InboxItemDetails details(CurrentUser me, InboxItem i) {
        String label = i.getFlatId() == null ? null : flats.labels(List.of(i.getFlatId())).get(i.getFlatId());
        InboxItemDetails.InboxItemSource source = null;
        if (i.getSourceKind() != null) {
            Source s = Source.of(i.getSourceKind(), i.getSourceId());
            NotificationSourceAccess a = access.get(s.kind());
            source = new InboxItemDetails.InboxItemSource(s.kind(), s.id(), a != null && a.available(me.memberId(), s));
        }
        return new InboxItemDetails(i.getId(), i.getType(), i.getCategory(), i.getTitle(), bodyStart(i.getBody()), i.getCreatedAt(), i.isRead(),
                label, i.getBody(), i.getReadAt(), source);
    }

    static String bodyStart(String body) {
        if (body.codePointCount(0, body.length()) <= BODY_START) {
            return body;
        }
        return body.substring(0, body.offsetByCodePoints(0, BODY_START));
    }
}
