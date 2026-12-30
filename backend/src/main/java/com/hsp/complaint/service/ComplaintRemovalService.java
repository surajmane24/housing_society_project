package com.hsp.complaint.service;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.ForbiddenException;
import com.hsp.common.error.HspException;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.security.CurrentUser;
import com.hsp.complaint.dto.ComplaintRemovalForm;
import com.hsp.complaint.dto.HandlerComplaintView;
import com.hsp.complaint.entity.Complaint;
import com.hsp.complaint.entity.ComplaintEntry;
import com.hsp.complaint.entity.ComplaintPhoto;
import com.hsp.complaint.entity.EntryKind;
import com.hsp.complaint.entity.RemovedHow;
import com.hsp.complaint.entity.RemovedKind;
import com.hsp.complaint.repository.ComplaintEntryRepository;
import com.hsp.complaint.service.ComplaintRules.Text;
import com.hsp.complaint.service.ComplaintStatusPolicy.Action;
import com.hsp.complaint.service.ComplaintSteps.Opened;
import com.hsp.complaint.service.ComplaintSteps.Request;
import com.hsp.complaint.service.ComplaintVisibility.View;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A handler takes a text or a photo away for good (US-11, D-11), and everybody his own photo while the complaint is not closed. A text is deleted from the record; a
 * photo opens for nobody from now on, and {@code FilePurgeJob} deletes its bytes. What stays is when, who, what kind of thing and why, for handlers only. No status,
 * target, star or number of a step changes, and the raiser's "last update" does not move (AC-11.6, design 0.7).
 */
@Service
public class ComplaintRemovalService {

    enum Target {
        TITLE,
        DESCRIPTION,
        PLACE,
        ENTRY_TEXT,
        RATING_TEXT,
        PHOTO;

        /** It is named by an id: of an entry, or of a photo. */
        boolean needsId() {
            return this == ENTRY_TEXT || this == PHOTO;
        }
    }

    private final ComplaintSteps steps;
    private final ComplaintVisibility visibility;
    private final ComplaintEntryRepository entries;
    private final ComplaintPhotos photos;
    private final HandlerComplaintViews views;
    private final ComplaintAudit audit;

    ComplaintRemovalService(ComplaintSteps steps, ComplaintVisibility visibility, ComplaintEntryRepository entries, ComplaintPhotos photos, HandlerComplaintViews views,
            ComplaintAudit audit) {
        this.steps = steps;
        this.visibility = visibility;
        this.entries = entries;
        this.photos = photos;
        this.views = views;
        this.audit = audit;
    }

    @Transactional
    public HandlerComplaintView remove(CurrentUser caller, UUID id, String key, ComplaintRemovalForm form) {
        List<FieldViolation> v = new ArrayList<>();
        Target target = ComplaintRules.choice(v, "target", Target.values(), form.target());
        if (target != null && target.needsId() && form.targetId() == null) {
            v.add(new FieldViolation("targetId", "validation.required"));
        } else if (target != null && !target.needsId() && form.targetId() != null) {
            v.add(new FieldViolation("targetId", "validation.invalid"));
        }
        // whether a photo needs a reason is known only when the photo is known
        String reason = target == Target.PHOTO ? ComplaintRules.checkIfGiven(v, Text.REMOVAL_REASON, "reason", form.reason()) : ComplaintRules.check(v, Text.REMOVAL_REASON, "reason", form.reason());
        ComplaintRules.require(v);
        Opened s = steps.open(caller, id, View.HANDLER, Request.of(key, "REMOVE", id, caller, target, form.targetId(), reason));
        Complaint c = s.complaint();
        if (!s.repeated()) {
            ComplaintSteps.requirePossible(Action.REMOVE, s);
            if (target == Target.PHOTO) {
                ComplaintPhoto photo = photos.require(c, form.targetId(), View.HANDLER);
                requireStillThere(photo);
                if (reason == null && !(isOwn(photo, caller) && ComplaintStatusPolicy.allowed(Action.REMOVE_OWN_PHOTO, c.getStatus(), s.side()))) {
                    throw ComplaintRules.refused("reason", "validation.required");
                }
                removePhoto(s, photo, reason);
            } else {
                RemovedKind kind = target == Target.ENTRY_TEXT ? removeFromEntry(c, form.targetId(), s.now()) : removeFromComplaint(c, target, s.now());
                if (target == Target.RATING_TEXT) {
                    steps.forgetRequests(c, EntryKind.CONFIRMED, EntryKind.RATED); // it came with one of the two
                }
                steps.save(s, s.entry(EntryKind.TEXT_REMOVED).removed(kind, form.targetId(), reason));
                audit.textRemoved(c, kind, reason);
            }
        }
        return views.view(c, visibility.isRaiser(caller, c), caller.memberId());
    }

    /** R10 (AC-11.3, AC-11.5): the raiser and a photo he attached himself. That of an internal note is an id that does not exist, whatever the status is. */
    @Transactional
    public void removeOwnPhoto(CurrentUser caller, UUID id, UUID photoId, String key) {
        visibility.requireResident(caller);
        Opened s = steps.open(caller, id, View.RAISER, Request.of(key, "REMOVE_PHOTO", id, caller, photoId));
        if (s.repeated()) {
            return;
        }
        ComplaintPhoto photo = photos.require(s.complaint(), photoId, View.RAISER);
        if (!isOwn(photo, caller)) {
            throw new ForbiddenException("The photo belongs to somebody else");
        }
        if (!ComplaintStatusPolicy.allowed(Action.REMOVE_OWN_PHOTO, s.complaint().getStatus(), s.side())) {
            throw new HspException(ErrorCode.COMPLAINT_CLOSED, "No photo of a closed complaint is taken away by its author");
        }
        requireStillThere(photo);
        removePhoto(s, photo, null);
    }

    private void removePhoto(Opened s, ComplaintPhoto photo, String reason) {
        RemovedHow how = isOwn(photo, s.caller()) ? RemovedHow.AUTHOR : RemovedHow.COMMITTEE;
        photos.takeAway(s.complaint(), photo, how, s.caller().memberId(), s.now());
        steps.save(s, s.entry(EntryKind.PHOTO_REMOVED).removed(RemovedKind.PHOTO, photo.getEntryId(), reason));
        audit.photoRemoved(s.complaint(), how, reason);
    }

    private static boolean isOwn(ComplaintPhoto photo, CurrentUser caller) {
        return photo.getUploadedByMemberId().equals(caller.memberId());
    }

    private static void requireStillThere(ComplaintPhoto photo) {
        if (photo.getRemovedAt() != null) {
            throw new HspException(ErrorCode.COMPLAINT_ALREADY_REMOVED, "The photo was taken away before");
        }
    }

    private static RemovedKind removeFromComplaint(Complaint c, Target target, Instant at) {
        return switch (target) {
            case TITLE -> {
                requireThere(c.getTitle(), c.getTitleRemovedAt());
                c.removeTitle(at);
                yield RemovedKind.TITLE;
            }
            case DESCRIPTION -> {
                requireThere(c.getDescription(), c.getDescriptionRemovedAt());
                c.removeDescription(at);
                yield RemovedKind.DESCRIPTION;
            }
            case PLACE -> {
                requireThere(c.getPlace(), c.getPlaceRemovedAt());
                c.removePlace(at);
                yield RemovedKind.PLACE;
            }
            case RATING_TEXT -> {
                requireThere(c.getRatingText(), c.getRatingTextRemovedAt());
                c.removeRatingText(at);
                yield RemovedKind.RATING_TEXT;
            }
            case ENTRY_TEXT, PHOTO -> throw new IllegalArgumentException(target + " is no text of the complaint itself");
        };
    }

    private RemovedKind removeFromEntry(Complaint c, UUID entryId, Instant at) {
        ComplaintEntry e = entries.findById(entryId).filter(x -> x.getComplaintId().equals(c.getId())).orElseThrow(ComplaintRemovalService::noSuchText);
        requireThere(e.getText(), e.getTextRemovedAt());
        e.removeText(at);
        return switch (e.getKind()) {
            case COMMENT -> RemovedKind.COMMENT;
            case NOTE -> RemovedKind.NOTE;
            case RESOLVED -> RemovedKind.RESOLUTION_NOTE;
            case REOPENED_BY_RAISER, REOPENED_BY_HANDLER, WITHDRAWN -> RemovedKind.REASON;
            default -> throw noSuchText(); // no other kind has a text (V25)
        };
    }

    private static void requireThere(String text, Instant removedAt) {
        if (removedAt != null) {
            throw new HspException(ErrorCode.COMPLAINT_ALREADY_REMOVED, "The text was taken away before");
        }
        if (text == null) {
            throw noSuchText();
        }
    }

    private static NotFoundException noSuchText() {
        return new NotFoundException("The complaint has no such text");
    }
}
