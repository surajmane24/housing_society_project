package com.hsp.complaint.service;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.HspException;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.security.CurrentUser;
import com.hsp.complaint.dto.ComplaintRemovalForm;
import com.hsp.complaint.dto.HandlerComplaintView;
import com.hsp.complaint.entity.Complaint;
import com.hsp.complaint.entity.ComplaintEntry;
import com.hsp.complaint.entity.EntryKind;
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
 * A handler takes a text away for good (US-11, D-11): it is deleted from the record. What stays is when, who, what kind of text and why, for handlers only. No
 * status, target, star or number of a step changes, and the raiser's "last update" does not move (AC-11.6, design 0.7).
 */
@Service
public class ComplaintRemovalService {

    enum Target {
        TITLE,
        DESCRIPTION,
        ENTRY_TEXT,
        RATING_TEXT
    }

    private final ComplaintSteps steps;
    private final ComplaintVisibility visibility;
    private final ComplaintEntryRepository entries;
    private final HandlerComplaintViews views;
    private final ComplaintAudit audit;

    ComplaintRemovalService(ComplaintSteps steps, ComplaintVisibility visibility, ComplaintEntryRepository entries, HandlerComplaintViews views, ComplaintAudit audit) {
        this.steps = steps;
        this.visibility = visibility;
        this.entries = entries;
        this.views = views;
        this.audit = audit;
    }

    @Transactional
    public HandlerComplaintView remove(CurrentUser caller, UUID id, String key, ComplaintRemovalForm form) {
        List<FieldViolation> v = new ArrayList<>();
        Target target = ComplaintRules.choice(v, "target", Target.values(), form.target());
        if (target == Target.ENTRY_TEXT && form.targetId() == null) {
            v.add(new FieldViolation("targetId", "validation.required"));
        } else if (target != null && target != Target.ENTRY_TEXT && form.targetId() != null) {
            v.add(new FieldViolation("targetId", "validation.invalid"));
        }
        String reason = ComplaintRules.check(v, Text.REMOVAL_REASON, "reason", form.reason());
        ComplaintRules.require(v);
        Opened s = steps.open(caller, id, View.HANDLER, Request.of(key, "REMOVE", id, caller, target, form.targetId(), reason));
        Complaint c = s.complaint();
        if (!s.repeated()) {
            ComplaintSteps.requirePossible(Action.REMOVE, s);
            RemovedKind kind = target == Target.ENTRY_TEXT ? removeFromEntry(c, form.targetId(), s.now()) : removeFromComplaint(c, target, s.now());
            steps.save(s, s.entry(EntryKind.TEXT_REMOVED).removed(kind, form.targetId(), reason));
            audit.textRemoved(c, kind, reason);
        }
        return views.view(c, visibility.isRaiser(caller, c), caller.memberId());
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
            case RATING_TEXT -> {
                requireThere(c.getRatingText(), c.getRatingTextRemovedAt());
                c.removeRatingText(at);
                yield RemovedKind.RATING_TEXT;
            }
            case ENTRY_TEXT -> throw new IllegalArgumentException("The text belongs to an entry");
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
