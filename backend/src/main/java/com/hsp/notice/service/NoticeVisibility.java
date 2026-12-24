package com.hsp.notice.service;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.security.RolePermissions;
import com.hsp.common.time.BusinessTime;
import com.hsp.notice.entity.Notice;
import com.hsp.notice.entity.NoticeState;
import com.hsp.notice.repository.NoticeRepository;
import com.hsp.people.service.NotificationContacts;
import com.hsp.people.service.NotificationContacts.ContactFacts;
import com.hsp.people.service.ResidenceLookup;
import java.time.Clock;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * <b>The one rule who sees which notice</b> (F-008 C-1, BR-3 to BR-5, US-10). Every door asks here, at every request: the feed, the search, the
 * details, later the files and "Open" of the Inbox. Nothing is remembered between requests: the permissions are those the database gives for
 * this request (ADR-006), the flats and the day are read now, so an ended link, a lost role or the end of the last day count at once.
 *
 * <p>For many people at once: {@link NoticeReaders}, with the same {@link #isReader}. In a query: {@link NoticeRepository#LIVE}.
 */
@Component
public class NoticeVisibility {

    /** A reader sees live notices; a manager can also open drafts, expired and withdrawn ones. */
    public enum Access {
        READER,
        MANAGER
    }

    private final NoticeRepository notices;
    private final NotificationContacts contacts;
    private final ResidenceLookup residences;
    private final Clock clock;

    public NoticeVisibility(NoticeRepository notices, NotificationContacts contacts, ResidenceLookup residences, Clock clock) {
        this.notices = notices;
        this.contacts = contacts;
        this.residences = residences;
        this.clock = clock;
    }

    /** Reads notices at all: with a current flat link, or by a permission that needs none (BR-3, BR-4). */
    static boolean isReader(Set<Permission> permissions, boolean hasFlat) {
        return permissions.contains(Permission.NOTICES_VIEW) && (hasFlat || permissions.contains(Permission.NOTICES_VIEW_WITHOUT_FLAT));
    }

    /** @throws HspException {@code NOTICES_NOT_LINKED}, the one answer for a person who is no reader, before any notice is looked at (R-5) */
    @Transactional(readOnly = true)
    public Access reader(CurrentUser caller) {
        if (caller.can(Permission.NOTICES_MANAGE)) {
            return Access.MANAGER;
        }
        if (!isReader(caller.permissions(), hasFlat(caller.memberId()))) {
            throw new HspException(ErrorCode.NOTICES_NOT_LINKED, "The caller has no current flat link");
        }
        return Access.READER;
    }

    /** @throws NotFoundException for an unknown notice, one of another society, and one that is not live unless the caller is a manager */
    @Transactional(readOnly = true)
    public Notice find(CurrentUser caller, UUID id) {
        Access access = reader(caller);
        return notices.findById(id).filter(n -> access == Access.MANAGER || isLive(n)).orElseThrow(() -> new NotFoundException("Notice not found"));
    }

    /** The same answer as {@link #find} for somebody who is not the caller ("Open" of an Inbox item). */
    @Transactional(readOnly = true)
    public boolean maySee(UUID memberId, Notice notice) {
        ContactFacts member = contacts.contacts(Set.of(memberId)).get(memberId);
        if (member == null || !member.isActive()) {
            return false;
        }
        Set<Permission> permissions = RolePermissions.of(member.roles());
        return permissions.contains(Permission.NOTICES_MANAGE) || isReader(permissions, hasFlat(memberId)) && isLive(notice);
    }

    /** Residents see the notice now. */
    public boolean isLive(Notice notice) {
        return notice.stateOn(BusinessTime.today(clock)) == NoticeState.PUBLISHED;
    }

    private boolean hasFlat(UUID memberId) {
        return residences.currentFlatLabels(Set.of(memberId)).containsKey(memberId);
    }
}
