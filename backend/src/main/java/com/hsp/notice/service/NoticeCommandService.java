package com.hsp.notice.service;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.time.BusinessTime;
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
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Every write of a notice (F-008 design 5.3): one transaction whose FIRST statement is {@link NoticeLock}, so nothing is read before it. Then:
 * is the caller still allowed, the notice, the version the person saw, the state, the form, the limits, the save, the audit row. All or
 * nothing (BR-21). Only {@link #publish} looks at the status before the version, so the slower of two managers reads "already published".
 */
@Service
public class NoticeCommandService {

    /** BR-11. */
    static final int MAX_PINNED = 3;
    /** BR-9: Urgent notices of a society in {@link #URGENT_WINDOW}. */
    static final int MAX_URGENT = 3;

    /** The notice, and whether this call saved it (201) or the same form had been saved before (200). */
    public record Created(NoticeDetails notice, boolean created) {}

    private final NoticeLock lock;
    private final CallerCheck callers;
    private final NoticeRepository notices;
    private final NoticeViews views;
    private final NoticeAudit audit;
    private final Clock clock;

    public NoticeCommandService(NoticeLock lock, CallerCheck callers, NoticeRepository notices, NoticeViews views, NoticeAudit audit, Clock clock) {
        this.lock = lock;
        this.callers = callers;
        this.notices = notices;
        this.views = views;
        this.audit = audit;
        this.clock = clock;
    }

    /** AC-2.1, 2.7, 4.2: the same form (key, content and person) sent again gives the notice of the first time and does nothing. */
    @Transactional
    public Created create(CurrentUser caller, String idempotencyKey, NoticeForm form) {
        UUID key = RequestKeys.parse(idempotencyKey);
        begin(caller);
        UUID member = caller.memberId();
        NoticeContent c = NoticeRules.clean(form.title(), form.category(), form.text(), form.showUntil());
        String hash = RequestKeys.sha256(c.title(), c.category(), c.text(), c.showUntil(), form.wantsPublish(), form.wantsUrgent(), form.wantsPin(), member);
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
        n = notices.saveAndFlush(n);
        audit.created(n);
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
        List<String> fields = changedFields(n, c);
        setFields(n, c);
        n.changed(before != NoticeState.DRAFT && (fields.contains("title") || fields.contains("text")), caller.memberId(), now());
        if (before == NoticeState.EXPIRED && n.stateOn(today) == NoticeState.PUBLISHED) {
            n.unpin(); // AC-5.8: it is live again but not pinned again, so there are never more than 3
        }
        notices.saveAndFlush(n);
        audit.changed(n, fields);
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
        notices.delete(n);
        audit.draftDeleted(n);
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
