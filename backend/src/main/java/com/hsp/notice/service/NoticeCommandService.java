package com.hsp.notice.service;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.storage.AttachResult;
import com.hsp.common.storage.StoredFileInfo;
import com.hsp.common.time.BusinessTime;
import com.hsp.common.time.DateText;
import com.hsp.common.web.RequestKeys;
import com.hsp.notice.dto.NoticeChange;
import com.hsp.notice.dto.NoticeDetails;
import com.hsp.notice.dto.NoticeForm;
import com.hsp.notice.entity.Notice;
import com.hsp.notice.entity.NoticeState;
import com.hsp.notice.entity.NoticeStatus;
import com.hsp.notice.repository.NoticeRepository;
import com.hsp.people.service.CallerCheck;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Every write of a notice (F-008 design 5.3): one transaction whose FIRST statement is {@link NoticeLock}, so nothing is read before it. Then:
 * is the caller still allowed, the notice, the version the person saw, the state, the form, the limits, the save, the audit row, the message. All or
 * nothing (BR-21). Only {@link #publish} looks at the status before the version, so the slower of two managers reads "already published".
 */
@Service
public class NoticeCommandService {

    /** BR-11. */
    static final int MAX_PINNED = 3;
    /** BR-9: Urgent notices of a society in {@link #URGENT_WINDOW}. */
    static final int MAX_URGENT = 3;
    static final Duration URGENT_WINDOW = Duration.ofHours(24);

    /** A change of one of these fields of a published notice shows "Updated" (AC-6.2). */
    private static final Set<String> CONTENT = Set.of("title", "text", "files");

    /** The notice, and whether this call saved it (201) or the same form had been saved before (200). */
    public record Created(NoticeDetails notice, boolean created) {}

    private final NoticeLock lock;
    private final CallerCheck callers;
    private final NoticeRepository notices;
    private final NoticeReaders readers;
    private final NoticeFiles files;
    private final NoticeViews views;
    private final NoticeAudit audit;
    private final NoticeNotifications messages;
    private final Clock clock;

    public NoticeCommandService(NoticeLock lock, CallerCheck callers, NoticeRepository notices, NoticeReaders readers, NoticeFiles files, NoticeViews views,
            NoticeAudit audit, NoticeNotifications messages, Clock clock) {
        this.lock = lock;
        this.callers = callers;
        this.notices = notices;
        this.readers = readers;
        this.files = files;
        this.views = views;
        this.audit = audit;
        this.messages = messages;
        this.clock = clock;
    }

    /** AC-2.1, 2.7, 4.2: the same form (key, content and person) sent again gives the notice of the first time and does nothing. */
    @Transactional
    public Created create(CurrentUser caller, String idempotencyKey, NoticeForm form) {
        UUID key = RequestKeys.parse(idempotencyKey);
        begin(caller);
        UUID member = caller.memberId();
        NoticeContent c = NoticeRules.clean(form.title(), form.category(), form.text(), form.showUntil());
        String hash = RequestKeys.sha256(c.title(), c.category(), c.text(), c.showUntil(), form.wantsPublish(), form.wantsUrgent(), form.wantsPin(), ids(form.fileIds()), member);
        Notice known = notices.findByRequestKey(key).orElse(null);
        if (known != null) {
            if (known.getRequestHash().equals(hash)) {
                return new Created(views.details(known, true), false);
            }
            throw new HspException(ErrorCode.NOTICE_ALREADY_SAVED, "The form key was used for another notice").with("noticeId", known.getId());
        }
        NoticeRules.require(NoticeRules.validate(c, BusinessTime.today(clock), true));
        Notice n = new Notice(member, key, hash);
        setFields(n, c);
        Instant now = now();
        if (form.wantsPublish()) {
            makePublic(n, form.wantsUrgent(), member, now);
            if (form.wantsPin()) {
                requirePinFree();
                n.pin(now);
            }
        }
        n = notices.saveAndFlush(n); // the files need its id
        int attached = files.attach(n, form.fileIds(), member).added();
        audit.created(n, attached);
        if (form.wantsPublish()) {
            audit.published(n, attached, readers.count());
            if (form.wantsPin()) {
                audit.pinned(n);
            }
            messages.published(n);
        }
        return new Created(views.details(n, true), true);
    }

    /**
     * US-2 and US-6: the whole form again, for a draft and for a published or expired notice; the pin, the mark Urgent and the read receipts
     * stay. A last day that nobody touched is not checked (R-9).
     */
    @Transactional
    public NoticeDetails change(CurrentUser caller, UUID id, NoticeChange request) {
        begin(caller);
        Notice n = load(id);
        n.requireVersion(request.version());
        LocalDate today = BusinessTime.today(clock);
        NoticeState before = n.stateOn(today);
        if (before == NoticeState.WITHDRAWN) {
            throw refused(ErrorCode.NOTICE_WITHDRAWN, n);
        }
        NoticeContent c = NoticeRules.clean(request.title(), request.category(), request.text(), request.showUntil());
        NoticeRules.require(NoticeRules.validate(c, today, !Objects.equals(c.showUntil(), n.getShowUntil())));
        AttachResult attached = files.attach(n, request.fileIds(), caller.memberId());
        List<String> fields = changedFields(n, c);
        if (attached.changed()) {
            fields.add("files");
        }
        setFields(n, c);
        n.changed(before != NoticeState.DRAFT && fields.stream().anyMatch(CONTENT::contains), caller.memberId(), now());
        if (before == NoticeState.EXPIRED && n.stateOn(today) == NoticeState.PUBLISHED) {
            n.unpin(); // AC-5.8: it is live again but not pinned again, so there are never more than 3
        }
        notices.saveAndFlush(n);
        audit.changed(n, fields, attached);
        return views.details(n, true);
    }

    /** AC-2.8: only a draft; a published notice is withdrawn (BR-6). */
    @Transactional
    public void delete(CurrentUser caller, UUID id, Long version) {
        begin(caller);
        Notice n = load(id);
        n.requireVersion(version);
        if (n.getStatus() != NoticeStatus.DRAFT) {
            throw refused(ErrorCode.NOTICE_NOT_DRAFT, n);
        }
        int removed = files.attach(n, List.of(), caller.memberId()).removed();
        notices.delete(n);
        audit.draftDeleted(n, removed);
    }

    /**
     * AC-3.7: takes one file away, in every status, also of a withdrawn notice. Nobody can read it from now on, and {@code FilePurgeJob} deletes it.
     * What people may still read counts as changed (AC-6.2); the version always goes up.
     */
    @Transactional
    public void removeFile(CurrentUser caller, UUID id, UUID fileId, Long version) {
        begin(caller);
        Notice n = load(id);
        List<StoredFileInfo> attached = files.of(n);
        StoredFileInfo gone = attached.stream().filter(f -> f.id().equals(fileId)).findFirst()
                .orElseThrow(() -> new HspException(ErrorCode.FILE_NOT_FOUND, "Notice " + id + " has no such file"));
        n.requireVersion(version);
        files.attach(n, attached.stream().map(StoredFileInfo::id).filter(f -> !f.equals(fileId)).toList(), caller.memberId());
        n.changed(n.getStatus() == NoticeStatus.PUBLISHED, caller.memberId(), now());
        notices.saveAndFlush(n);
        audit.fileRemoved(n, gone);
    }

    @Transactional
    public NoticeDetails publish(CurrentUser caller, UUID id, Long version, boolean urgent) {
        begin(caller);
        Notice n = load(id);
        if (n.getStatus() != NoticeStatus.DRAFT) {
            throw refused(ErrorCode.NOTICE_ALREADY_PUBLISHED, n);
        }
        n.requireVersion(version);
        // AC-4.3: the day may have passed since the draft was saved
        NoticeRules.require(NoticeRules.validate(new NoticeContent(n.getTitle(), n.getCategory(), false, n.getBody(), n.getShowUntil()), BusinessTime.today(clock), true));
        makePublic(n, urgent, caller.memberId(), now());
        notices.saveAndFlush(n);
        audit.published(n, files.of(n).size(), readers.count());
        messages.published(n);
        return views.details(n, true);
    }

    /** AC-5.1 to 5.4: at most 3 pinned notices that are live. A pinned notice stays as it is. */
    @Transactional
    public NoticeDetails pin(CurrentUser caller, UUID id, Long version) {
        Notice n = toPin(caller, id, version);
        if (n.getPinnedAt() == null) {
            requirePinFree();
            n.pin(now());
            notices.saveAndFlush(n);
            audit.pinned(n);
        }
        return views.details(n, true);
    }

    @Transactional
    public NoticeDetails unpin(CurrentUser caller, UUID id, Long version) {
        Notice n = toPin(caller, id, version);
        if (n.getPinnedAt() != null) {
            n.unpin();
            notices.saveAndFlush(n);
            audit.unpinned(n);
        }
        return views.details(n, true);
    }

    /** AC-6.4, 6.5: final. */
    @Transactional
    public NoticeDetails withdraw(CurrentUser caller, UUID id, Long version, String reason) {
        begin(caller);
        Notice n = load(id);
        n.requireVersion(version);
        if (n.getStatus() == NoticeStatus.DRAFT) {
            throw refused(ErrorCode.NOTICE_NOT_PUBLISHED, n);
        }
        if (n.getStatus() == NoticeStatus.WITHDRAWN) {
            throw refused(ErrorCode.NOTICE_WITHDRAWN, n);
        }
        n.withdraw(NoticeRules.requireReason(reason), caller.memberId(), now());
        notices.saveAndFlush(n);
        audit.withdrawn(n);
        return views.details(n, true);
    }

    /** N10: how many more Urgent notices are possible now, and when the next one is. */
    @Transactional(readOnly = true)
    public UrgentRoom urgentRoom() {
        return urgentRoom(now());
    }

    /** @param nextAt null while {@code left} is more than 0 */
    public record UrgentRoom(int left, Instant nextAt) {}

    /** A withdrawn Urgent notice counts too: its push went out (Q25). */
    private UrgentRoom urgentRoom(Instant now) {
        List<Instant> newest = notices.urgentAfter(now.minus(URGENT_WINDOW), Limit.of(MAX_URGENT));
        return newest.size() < MAX_URGENT ? new UrgentRoom(MAX_URGENT - newest.size(), null) : new UrgentRoom(0, newest.get(MAX_URGENT - 1).plus(URGENT_WINDOW));
    }

    private void makePublic(Notice n, boolean urgent, UUID memberId, Instant now) {
        if (urgent) {
            UrgentRoom room = urgentRoom(now);
            if (room.left() == 0) {
                throw new HspException(ErrorCode.NOTICE_URGENT_LIMIT, "The limit of Urgent notices is reached", List.of(), DateText.dateTime(room.nextAt())).with("retryAt", room.nextAt().toString());
            }
        }
        n.publish(urgent, memberId, now);
    }

    private Notice toPin(CurrentUser caller, UUID id, Long version) {
        begin(caller);
        Notice n = load(id);
        n.requireVersion(version);
        if (n.stateOn(BusinessTime.today(clock)) != NoticeState.PUBLISHED) {
            throw refused(ErrorCode.NOTICE_NOT_LIVE, n);
        }
        return n;
    }

    private void requirePinFree() {
        if (notices.countPinned(BusinessTime.today(clock)) >= MAX_PINNED) {
            throw new HspException(ErrorCode.NOTICE_PIN_LIMIT, "The limit of pinned notices is reached");
        }
    }

    /** The lock first, then the caller as the person is now (AC-4.8). */
    private void begin(CurrentUser caller) {
        lock.acquire();
        callers.requireStillAllowed(caller, Permission.NOTICES_MANAGE);
    }

    private Notice load(UUID id) {
        return notices.findById(id).orElseThrow(() -> new NotFoundException("Notice not found"));
    }

    private static HspException refused(ErrorCode code, Notice n) {
        return new HspException(code, "Notice " + n.getId() + " is " + n.getStatus());
    }

    private static void setFields(Notice n, NoticeContent c) {
        n.setFields(c.title(), c.category(), c.text(), c.showUntil());
    }

    private static String ids(List<UUID> fileIds) {
        return fileIds == null ? "" : fileIds.stream().map(String::valueOf).collect(Collectors.joining(","));
    }

    private static List<String> changedFields(Notice n, NoticeContent c) {
        List<String> fields = new ArrayList<>();
        if (!n.getTitle().equals(c.title())) {
            fields.add("title");
        }
        if (!n.getBody().equals(c.text())) {
            fields.add("text");
        }
        if (n.getCategory() != c.category()) {
            fields.add("category");
        }
        if (!Objects.equals(n.getShowUntil(), c.showUntil())) {
            fields.add("showUntil");
        }
        return fields;
    }

    /** As exact as the database keeps it, so the first answer and every later one show the same time. */
    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
