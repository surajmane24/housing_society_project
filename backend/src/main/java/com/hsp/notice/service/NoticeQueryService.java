package com.hsp.notice.service;

import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.text.SearchText;
import com.hsp.common.time.BusinessTime;
import com.hsp.notice.dto.NoticeAudience;
import com.hsp.notice.dto.NoticeDetails;
import com.hsp.notice.dto.NoticeFeedItem;
import com.hsp.notice.dto.NoticeListItem;
import com.hsp.notice.dto.NoticeReadCount;
import com.hsp.notice.entity.Notice;
import com.hsp.notice.entity.NoticeCategory;
import com.hsp.notice.entity.NoticeState;
import com.hsp.notice.entity.NoticeStatus;
import com.hsp.notice.repository.NoticeRepository;
import com.hsp.notification.api.NotificationReadState;
import com.hsp.notification.api.Source;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What is read of notices: the feed (N1), one notice (N2) and the committee's list of all notices (N3). */
@Service
@Transactional(readOnly = true)
public class NoticeQueryService {

    private final NoticeRepository notices;
    private final NoticeVisibility visibility;
    private final NoticeReaders readers;
    private final NoticeReadService reads;
    private final NotificationReadState inbox;
    private final NoticePublishLimits limits;
    private final NoticeFiles files;
    private final NoticeViews views;
    private final Clock clock;

    NoticeQueryService(NoticeRepository notices, NoticeVisibility visibility, NoticeReaders readers, NoticeReadService reads, NotificationReadState inbox, NoticePublishLimits limits,
            NoticeFiles files, NoticeViews views, Clock clock) {
        this.notices = notices;
        this.visibility = visibility;
        this.readers = readers;
        this.reads = reads;
        this.inbox = inbox;
        this.limits = limits;
        this.files = files;
        this.views = views;
        this.clock = clock;
    }

    /**
     * US-8: live notices, pinned first, then the newest; for a manager too (AC-8.3).
     *
     * @param unreadOnly only those the person has not opened
     * @param q          2 to 100 characters in title or text, in any case; blank = absent
     */
    public PageResponse<NoticeFeedItem> feed(CurrentUser caller, NoticeCategory category, boolean unreadOnly, String q, PageQuery page) {
        visibility.reader(caller);
        var found = notices.feed(caller.memberId(), BusinessTime.today(clock), categories(category), pattern(q), unreadOnly, PageRequest.of(page.page(), page.size()));
        Map<UUID, NoticeFiles.Counts> counts = files.counts(found.getContent().stream().map(row -> row.notice().getId()).toList());
        return PageResponse.of(found, row -> views.feedItem(row.notice(), row.readId() == null, counts.get(row.notice().getId())));
    }

    /**
     * US-9: one notice. Opening a live one <b>is</b> the read receipt (AC-9.4, R-3), so this writes: once per person, and once more after a
     * change of the content. The person's Inbox item about it becomes Read too, so a push that is still held is not sent. A manager who opens a draft,
     * an expired or a withdrawn notice leaves no receipt.
     */
    @Transactional
    public NoticeDetails open(CurrentUser caller, UUID id) {
        // the time of the opening; whether the content was the newest one is told by its version, which comes with the text (B-071)
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        Notice n = visibility.find(caller, id);
        if (visibility.isLive(n)) {
            reads.record(n, caller.memberId(), now);
            inbox.markRead(caller.memberId(), Source.of(NoticeNotificationTypes.SOURCE_KIND, id));
        }
        return views.details(n, caller.can(Permission.NOTICES_MANAGE));
    }

    /** AC-4.1, 4.6: the numbers of the two confirmations before publishing. */
    public NoticeAudience audience(CurrentUser caller) {
        long recipients = readers.all().stream().filter(r -> !r.memberId().equals(caller.memberId())).count();
        var room = limits.room(true, clock.instant().truncatedTo(ChronoUnit.MICROS));
        return new NoticeAudience((int) recipients, room.left(), room.nextAt());
    }

    /**
     * US-7, with "Read by x of y" for a caller who may see read receipts (AC-7.1).
     *
     * @param state absent = all
     * @param q     2 to 100 characters in title or text, in any case; blank = absent
     */
    public PageResponse<NoticeListItem> all(CurrentUser caller, NoticeState state, NoticeCategory category, String q, PageQuery page) {
        Set<NoticeStatus> statuses = state == null ? EnumSet.allOf(NoticeStatus.class) : EnumSet.of(switch (state) {
            case DRAFT -> NoticeStatus.DRAFT;
            case PUBLISHED, EXPIRED -> NoticeStatus.PUBLISHED;
            case WITHDRAWN -> NoticeStatus.WITHDRAWN;
        });
        Sort.Order asked = page.sort().getOrderFor("publishedAt");
        Page<Notice> found = notices.findAll(statuses, state != NoticeState.EXPIRED, state != NoticeState.PUBLISHED, BusinessTime.today(clock), categories(category), pattern(q),
                asked != null && asked.isAscending(), PageRequest.of(page.page(), page.size()));
        Map<UUID, NoticeReadCount> read = caller.can(Permission.NOTICE_READS_VIEW)
                ? reads.readCounts(found.getContent().stream().filter(n -> n.getPublishedAt() != null).map(Notice::getId).toList()) : Map.of();
        Map<UUID, NoticeFiles.Counts> counts = files.counts(found.getContent().stream().map(Notice::getId).toList());
        return PageResponse.of(found, n -> views.listItem(n, counts.get(n.getId()).all(), read.get(n.getId())));
    }

    private static Set<NoticeCategory> categories(NoticeCategory category) {
        return category == null ? EnumSet.allOf(NoticeCategory.class) : EnumSet.of(category);
    }

    /** {@code %}, {@code _} and {@code \} of the person are letters like any other. */
    private static String pattern(String q) {
        String text = NoticeRules.requireSearch(q);
        return text == null ? "%" : SearchText.contains(text);
    }
}
