package com.hsp.notice.service;

import com.hsp.common.storage.StoredFileInfo;
import com.hsp.common.text.TextRules;
import com.hsp.common.time.BusinessTime;
import com.hsp.notice.dto.NoticeActions;
import com.hsp.notice.dto.NoticeDetails;
import com.hsp.notice.dto.NoticeFeedItem;
import com.hsp.notice.dto.NoticeFileView;
import com.hsp.notice.dto.NoticeListItem;
import com.hsp.notice.dto.NoticeManageView;
import com.hsp.notice.dto.NoticePersonRef;
import com.hsp.notice.dto.NoticeReadCount;
import com.hsp.notice.entity.Notice;
import com.hsp.notice.entity.NoticeState;
import com.hsp.people.service.ResidentAccessService;
import com.hsp.people.service.ResidentAccessService.MemberSummary;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/**
 * Turns a notice into what the caller sees. It reads the state only to show it to a manager; <b>whether</b> somebody gets the notice is
 * decided before, in {@code NoticeVisibility}. In the caller's transaction.
 */
@Component
class NoticeViews {

    private static final String UNKNOWN = "Unknown";
    private static final int FEED_TEXT = 200;

    private final ResidentAccessService access;
    private final NoticeFiles files;
    private final Clock clock;

    NoticeViews(ResidentAccessService access, NoticeFiles files, Clock clock) {
        this.access = access;
        this.files = files;
        this.clock = clock;
    }

    /** @param manager the caller has {@code NOTICES_MANAGE}; for anybody else the whole manager part is absent */
    NoticeDetails details(Notice n, boolean manager) {
        LocalDate today = BusinessTime.today(clock);
        List<StoredFileInfo> attached = files.of(n);
        return new NoticeDetails(n.getId(), n.getTitle(), n.getCategory(), n.getBody(), n.getPublishedAt(), n.getContentChangedAt(), n.isUrgent(), n.isPinnedOn(today),
                attached.stream().map(NoticeFileView::of).toList(), manager ? manage(n, today, !attached.isEmpty()) : null);
    }

    /** AC-8.1. The start of the text is cut between two characters, never inside an emoji. */
    NoticeFeedItem feedItem(Notice n, boolean isNew, NoticeFiles.Counts counts) {
        String text = n.getBody();
        String start = TextRules.length(text) > FEED_TEXT ? text.substring(0, text.offsetByCodePoints(0, FEED_TEXT)) : text;
        return new NoticeFeedItem(NoticeFeedItem.Type.NOTICE, n.getId(), n.getTitle(), n.getCategory(), n.getPublishedAt(), start.replace('\n', ' '), n.isUrgent(),
                n.isPinnedOn(BusinessTime.today(clock)), isNew, counts.pictures(), counts.pdfs());
    }

    /** @param read null for a draft, and when the caller may not see it */
    NoticeListItem listItem(Notice n, int fileCount, NoticeReadCount read) {
        LocalDate today = BusinessTime.today(clock);
        return new NoticeListItem(n.getId(), n.getTitle(), n.getCategory(), n.stateOn(today), n.isUrgent(), n.isPinnedOn(today), n.getPublishedAt(), n.getShowUntil(), fileCount, read);
    }

    private NoticeManageView manage(Notice n, LocalDate today, boolean hasFiles) {
        Set<UUID> people = Stream.of(n.getCreatedByMemberId(), n.getPublishedByMemberId(), n.getChangedByMemberId(), n.getWithdrawnByMemberId()).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, MemberSummary> names = access.summaries(people, false);
        return new NoticeManageView(n.getVersion(), n.stateOn(today), n.getShowUntil(), person(names, n.getCreatedByMemberId()), asStored(n.getCreatedAt()), person(names, n.getPublishedByMemberId()),
                person(names, n.getChangedByMemberId()), n.getChangedAt(), person(names, n.getWithdrawnByMemberId()), n.getWithdrawnAt(), n.getWithdrawReason(), actions(n, today, hasFiles));
    }

    /** The time of creation comes from the auditing, finer than the database keeps it: rounded like the driver does, so the first answer equals every later one. */
    private static Instant asStored(Instant at) {
        return at.plusNanos(500).truncatedTo(ChronoUnit.MICROS);
    }

    private static NoticeActions actions(Notice n, LocalDate today, boolean hasFiles) {
        NoticeState state = n.stateOn(today);
        boolean draft = state == NoticeState.DRAFT;
        boolean live = state == NoticeState.PUBLISHED;
        boolean pinned = n.isPinnedOn(today);
        return new NoticeActions(state != NoticeState.WITHDRAWN, draft, draft, live && !pinned, pinned, live || state == NoticeState.EXPIRED, state != NoticeState.WITHDRAWN, hasFiles);
    }

    private static NoticePersonRef person(Map<UUID, MemberSummary> names, UUID memberId) {
        if (memberId == null) {
            return null;
        }
        MemberSummary s = names.get(memberId);
        return new NoticePersonRef(memberId, s == null ? UNKNOWN : s.name());
    }
}
