package com.hsp.notice.service;

import com.hsp.common.time.BusinessTime;
import com.hsp.notice.dto.NoticeActions;
import com.hsp.notice.dto.NoticeDetails;
import com.hsp.notice.dto.NoticeListItem;
import com.hsp.notice.dto.NoticeManageView;
import com.hsp.notice.dto.NoticePersonRef;
import com.hsp.notice.entity.Notice;
import com.hsp.notice.entity.NoticeState;
import com.hsp.people.service.ResidentAccessService;
import com.hsp.people.service.ResidentAccessService.MemberSummary;
import java.time.Clock;
import java.time.LocalDate;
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

    private final ResidentAccessService access;
    private final Clock clock;

    NoticeViews(ResidentAccessService access, Clock clock) {
        this.access = access;
        this.clock = clock;
    }

    /** @param manager the caller has {@code NOTICES_MANAGE}; for anybody else the whole manager part is absent */
    NoticeDetails details(Notice n, boolean manager) {
        LocalDate today = BusinessTime.today(clock);
        return new NoticeDetails(n.getId(), n.getTitle(), n.getCategory(), n.getBody(), n.getPublishedAt(), n.getContentChangedAt(), n.isUrgent(), n.isPinnedOn(today), List.of(),
                manager ? manage(n, today) : null);
    }

    NoticeListItem listItem(Notice n) {
        LocalDate today = BusinessTime.today(clock);
        return new NoticeListItem(n.getId(), n.getTitle(), n.getCategory(), n.stateOn(today), n.isUrgent(), n.isPinnedOn(today), n.getPublishedAt(), n.getShowUntil(), 0);
    }

    private NoticeManageView manage(Notice n, LocalDate today) {
        Set<UUID> people = Stream.of(n.getCreatedByMemberId(), n.getPublishedByMemberId(), n.getChangedByMemberId(), n.getWithdrawnByMemberId()).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, MemberSummary> names = access.summaries(people, false);
        return new NoticeManageView(n.getVersion(), n.stateOn(today), n.getShowUntil(), person(names, n.getCreatedByMemberId()), n.getCreatedAt(), person(names, n.getPublishedByMemberId()),
                person(names, n.getChangedByMemberId()), n.getChangedAt(), person(names, n.getWithdrawnByMemberId()), n.getWithdrawnAt(), n.getWithdrawReason(), actions(n, today));
    }

    private static NoticeActions actions(Notice n, LocalDate today) {
        NoticeState state = n.stateOn(today);
        boolean draft = state == NoticeState.DRAFT;
        boolean live = state == NoticeState.PUBLISHED;
        boolean pinned = n.isPinnedOn(today);
        return new NoticeActions(state != NoticeState.WITHDRAWN, draft, draft, live && !pinned, pinned, live || state == NoticeState.EXPIRED, false, false);
    }

    private static NoticePersonRef person(Map<UUID, MemberSummary> names, UUID memberId) {
        if (memberId == null) {
            return null;
        }
        MemberSummary s = names.get(memberId);
        return new NoticePersonRef(memberId, s == null ? UNKNOWN : s.name());
    }
}
