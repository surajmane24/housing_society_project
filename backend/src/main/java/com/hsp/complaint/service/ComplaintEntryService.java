package com.hsp.complaint.service;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.HspException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.time.DateText;
import com.hsp.complaint.dto.ComplaintEntryForm;
import com.hsp.complaint.dto.HandlerComplaintView;
import com.hsp.complaint.dto.MyComplaintCommentForm;
import com.hsp.complaint.dto.ResidentComplaintView;
import com.hsp.complaint.entity.Complaint;
import com.hsp.complaint.entity.ComplaintEntry;
import com.hsp.complaint.entity.EntryKind;
import com.hsp.complaint.repository.ComplaintEntryRepository;
import com.hsp.complaint.service.ComplaintRules.Text;
import com.hsp.complaint.service.ComplaintStatusPolicy.Action;
import com.hsp.complaint.service.ComplaintSteps.Opened;
import com.hsp.complaint.service.ComplaintSteps.Request;
import com.hsp.complaint.service.ComplaintVisibility.View;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Comments and internal notes (US-10, design 5.4.3). Which of the two it is comes from the address and the form, never from who the person is. The lock of the
 * person comes first and the row of the complaint second, always (trap 7): behind them both limits hold for requests at the same moment.
 */
@Service
public class ComplaintEntryService {

    /** BR-17. */
    static final int MAX_PER_HOUR = 20;
    static final int MAX_PER_COMPLAINT = 100;
    private static final Duration HOUR = Duration.ofHours(1);

    /** @param created false when the same request came again: nothing was saved */
    public record Written<T>(T complaint, boolean created) {}

    private final ComplaintSteps steps;
    private final ComplaintLock lock;
    private final ComplaintVisibility visibility;
    private final ComplaintEntryRepository entries;
    private final ComplaintPhotos photos;
    private final ResidentComplaintViews residentViews;
    private final HandlerComplaintViews handlerViews;
    private final ComplaintAudit audit;
    private final ComplaintNotifications notifications;

    ComplaintEntryService(ComplaintSteps steps, ComplaintLock lock, ComplaintVisibility visibility, ComplaintEntryRepository entries, ComplaintPhotos photos,
            ResidentComplaintViews residentViews, HandlerComplaintViews handlerViews, ComplaintAudit audit, ComplaintNotifications notifications) {
        this.steps = steps;
        this.lock = lock;
        this.visibility = visibility;
        this.entries = entries;
        this.photos = photos;
        this.residentViews = residentViews;
        this.handlerViews = handlerViews;
        this.audit = audit;
        this.notifications = notifications;
    }

    /** R4: always a comment, also of a handler who raised the complaint. */
    @Transactional
    public Written<ResidentComplaintView> comment(CurrentUser caller, UUID id, String key, MyComplaintCommentForm form) {
        visibility.requireResident(caller); // a person without a flat learns nothing about the form
        List<FieldViolation> v = new ArrayList<>();
        ComplaintRules.kind(v, form.kind(), EntryKind.COMMENT.name());
        String text = ComplaintRules.check(v, Text.COMMENT, "text", form.text());
        List<UUID> photoIds = ComplaintRules.photoIds(v, form.photoIds());
        ComplaintRules.require(v);
        Opened s = write(caller, id, View.RAISER, EntryKind.COMMENT, text, photoIds, Request.of(key, "COMMENT", id, caller, text, photoIds));
        return new Written<>(residentViews.view(s.complaint(), caller.memberId()), !s.repeated());
    }

    /** H11: a note unless the form says "reply". */
    @Transactional
    public Written<HandlerComplaintView> noteOrReply(CurrentUser caller, UUID id, String key, ComplaintEntryForm form) {
        List<FieldViolation> v = new ArrayList<>();
        boolean reply = "REPLY".equals(ComplaintRules.kind(v, form.kind(), "NOTE", "REPLY"));
        String text = ComplaintRules.check(v, Text.COMMENT, "text", form.text());
        List<UUID> photoIds = ComplaintRules.photoIds(v, form.photoIds());
        ComplaintRules.require(v);
        Opened s = write(caller, id, View.HANDLER, reply ? EntryKind.COMMENT : EntryKind.NOTE, text, photoIds, Request.of(key, reply ? "REPLY" : "NOTE", id, caller, text, photoIds));
        return new Written<>(handlerViews.view(s.complaint(), visibility.isRaiser(caller, s.complaint()), caller.memberId()), !s.repeated());
    }

    private Opened write(CurrentUser caller, UUID id, View view, EntryKind kind, String text, List<UUID> photoIds, Request request) {
        lock.person(caller.memberId());
        Opened s = steps.open(caller, id, view, request);
        if (s.repeated()) {
            return s;
        }
        Complaint c = s.complaint();
        if (!ComplaintStatusPolicy.allowed(kind == EntryKind.NOTE ? Action.NOTE : Action.COMMENT, c.getStatus(), s.side())) {
            throw new HspException(ErrorCode.COMPLAINT_CLOSED, "No comment on a closed complaint");
        }
        requireRoom(caller.memberId(), c, s.now());
        ComplaintPhotos.requireRoom(c, photoIds.size());
        if (kind == EntryKind.NOTE) {
            c.addNote();
        } else {
            c.addComment(s.side(), s.now());
        }
        ComplaintEntry entry = s.entry(kind).text(text);
        steps.save(s, entry);
        photos.attach(c, entry, photoIds, caller.memberId(), s.now());
        audit.written(c, kind, photoIds.size());
        if (kind == EntryKind.COMMENT) {
            notifications.commented(c, entry); // a note makes no message (AC-14.5)
        }
        return s;
    }

    /** AC-10.8, notes and comments together. */
    private void requireRoom(UUID me, Complaint c, Instant now) {
        List<Instant> lastHour = entries.writtenAfter(me, now.minus(HOUR), Limit.of(MAX_PER_HOUR));
        if (lastHour.size() == MAX_PER_HOUR) {
            Instant next = lastHour.getLast().plus(HOUR);
            throw new HspException(ErrorCode.COMPLAINT_COMMENT_RATE, "The limit of comments in an hour is reached", List.of(), DateText.dateTime(next))
                    .with("retryAfterSeconds", Duration.between(now, next).toSeconds() + 1);
        }
        if (c.getCommentCount() + c.getNoteCount() >= MAX_PER_COMPLAINT) {
            throw new HspException(ErrorCode.COMPLAINT_COMMENT_LIMIT, "The complaint is full");
        }
    }
}
