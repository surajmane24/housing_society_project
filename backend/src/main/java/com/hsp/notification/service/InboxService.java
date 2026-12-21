package com.hsp.notification.service;

import com.hsp.common.audit.AuditLog;
import com.hsp.common.error.HspException;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.flat.service.FlatRecipients;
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
 * has no way to read another inbox. Also the read counts of a Source for read receipts (F-008).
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
        Page<InboxItem> found = items.findVisible(me.memberId(), visibleFlats(me), unreadOnly, category, PageRequest.of(page.page(), page.size()));
        Map<UUID, String> labels = flats.labels(found.getContent().stream().map(InboxItem::getFlatId).filter(Objects::nonNull).toList());
        List<InboxItemListItem> list = found.getContent().stream().map(i -> new InboxItemListItem(i.getId(), i.getType(), i.getCategory(),
                i.getTitle(), bodyStart(i.getBody()), i.getCreatedAt(), i.isRead(), labels.get(i.getFlatId()))).toList();
        return new InboxItemPage(list, found.getNumber(), found.getSize(), found.getTotalElements());
    }

    @Transactional(readOnly = true)
    public InboxCount unreadCount(CurrentUser me) {
        return new InboxCount(items.countUnread(me.memberId(), visibleFlats(me)));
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
        return new InboxCount(items.markAllRead(me.memberId(), visibleFlats(me), clock.instant(), AuditLog.currentActor()));
    }

    @Override
    @Transactional(readOnly = true)
    public ReadCounts counts(Source source) {
        return new ReadCounts(items.countReadOfSource(source.kind(), source.id()), items.countUnreadOfSource(source.kind(), source.id()));
    }

    private InboxItem find(CurrentUser me, UUID id) {
        return items.findVisible(id, me.memberId(), visibleFlats(me)).orElseThrow(() -> new NotFoundException("Inbox item not found"));
    }

    /** BR-17: the flats the caller has a current link to; never empty for the query (an id no flat has). */
    private Set<UUID> visibleFlats(CurrentUser me) {
        Set<UUID> current = flats.currentFlatIds(me.memberId());
        return current.isEmpty() ? Set.of(SocietyContext.NO_SOCIETY) : current;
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
