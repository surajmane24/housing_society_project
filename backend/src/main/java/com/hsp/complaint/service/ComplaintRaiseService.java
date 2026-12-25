package com.hsp.complaint.service;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.HspException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.time.DateText;
import com.hsp.common.web.RequestKeys;
import com.hsp.complaint.dto.ComplaintForm;
import com.hsp.complaint.dto.ResidentComplaintView;
import com.hsp.complaint.entity.Complaint;
import com.hsp.complaint.entity.ComplaintAbout;
import com.hsp.complaint.entity.ComplaintEntry;
import com.hsp.complaint.repository.ComplaintEntryRepository;
import com.hsp.complaint.repository.ComplaintRepository;
import com.hsp.complaint.service.ComplaintVisibility.View;
import com.hsp.complaint.store.ComplaintStore;
import com.hsp.people.service.CallerCheck;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** "Raise a complaint" (US-2, design 5.4.1): one transaction, and everything that is counted is counted behind the lock of the person. */
@Service
public class ComplaintRaiseService {

    /** BR-17. */
    static final int MAX_PER_DAY = 5;
    static final int MAX_NOT_CLOSED = 10;
    private static final Duration DAY = Duration.ofHours(24);

    /** @param created false when the same form came again: nothing was saved */
    public record Raised(ResidentComplaintView complaint, boolean created) {}

    private final ComplaintVisibility visibility;
    private final ComplaintLock lock;
    private final CallerCheck callers;
    private final ComplaintRepository complaints;
    private final ComplaintEntryRepository entries;
    private final ComplaintStore store;
    private final ComplaintPhotos photos;
    private final ResidentComplaintViews views;
    private final ComplaintAudit audit;
    private final ComplaintNotifications notifications;
    private final Clock clock;

    ComplaintRaiseService(ComplaintVisibility visibility, ComplaintLock lock, CallerCheck callers, ComplaintRepository complaints, ComplaintEntryRepository entries, ComplaintStore store,
            ComplaintPhotos photos, ResidentComplaintViews views, ComplaintAudit audit, ComplaintNotifications notifications, Clock clock) {
        this.visibility = visibility;
        this.lock = lock;
        this.callers = callers;
        this.complaints = complaints;
        this.entries = entries;
        this.store = store;
        this.photos = photos;
        this.views = views;
        this.audit = audit;
        this.notifications = notifications;
        this.clock = clock;
    }

    @Transactional
    public Raised raise(CurrentUser caller, String idempotencyKey, ComplaintForm form) {
        visibility.requireResident(caller); // a person without a flat learns nothing about the form
        UUID key = RequestKeys.parse(idempotencyKey);
        ComplaintContent c = ComplaintRules.clean(form.category(), form.about(), form.flatId(), form.place(), form.title(), form.description());
        List<FieldViolation> v = ComplaintRules.validate(c);
        List<UUID> photoIds = ComplaintRules.photoIds(v, form.photoIds());
        ComplaintRules.require(v);

        UUID me = caller.memberId();
        lock.person(me);
        String hash = RequestKeys.sha256(c.category(), c.about(), c.flatId(), c.place(), c.title(), c.description(), photoIds, me);
        Optional<Complaint> known = complaints.findByRequestKey(key);
        if (known.isPresent()) {
            return new Raised(views.view(sameForm(caller, known.get(), hash), me), false);
        }

        callers.requireStillAllowed(caller, Permission.COMPLAINTS_OWN);
        Set<UUID> myFlats = visibility.requireResident(caller); // again: it may have changed while this request waited
        if (c.about() == ComplaintAbout.FLAT && !myFlats.contains(c.flatId())) {
            throw ComplaintRules.notYourFlat();
        }
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        requireRoom(caller, now);

        ComplaintTargets.Rule target = ComplaintTargets.rule(c.category());
        Complaint saved = complaints.saveAndFlush(new Complaint(store.nextNumber(), c.category(), c.about(), c.flatId(), c.place(), c.title(), c.description(), me, now,
                ComplaintTargetTimes.answerBy(now, target.answerHours()), ComplaintTargetTimes.solveBy(now, target.solveDays()), key, hash));
        entries.saveAndFlush(ComplaintEntry.raised(saved));
        photos.attach(saved, null, photoIds, me, now);
        audit.raised(saved, photoIds.size());
        notifications.raised(saved);
        return new Raised(views.view(saved, me), true);
    }

    /** AC-2.6. The hash holds the person, so the key of somebody else is always "another form". */
    private Complaint sameForm(CurrentUser caller, Complaint known, String hash) {
        if (!known.getRequestHash().equals(hash)) {
            throw new HspException(ErrorCode.COMPLAINT_ALREADY_SAVED, "The form key was used for another complaint");
        }
        return visibility.find(caller, known.getId(), View.RAISER);
    }

    /** AC-15.1: every complaint he raised. AC-15.2: those he may see now. */
    private void requireRoom(CurrentUser caller, Instant now) {
        List<Instant> today = complaints.raisedAfter(caller.memberId(), now.minus(DAY), Limit.of(MAX_PER_DAY));
        if (today.size() == MAX_PER_DAY) {
            Instant nextAt = today.getLast().plus(DAY);
            throw new HspException(ErrorCode.COMPLAINT_DAILY_LIMIT, "The limit of complaints in 24 hours is reached", List.of(), DateText.dateTime(nextAt)).with("nextAt", nextAt.toString());
        }
        if (visibility.countMineNotClosed(caller) >= MAX_NOT_CLOSED) {
            throw new HspException(ErrorCode.COMPLAINT_OPEN_LIMIT, "The limit of complaints that are not closed is reached");
        }
    }
}
