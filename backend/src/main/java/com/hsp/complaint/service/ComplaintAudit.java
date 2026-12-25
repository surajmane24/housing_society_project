package com.hsp.complaint.service;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.text.TextRules;
import com.hsp.complaint.entity.ActorSide;
import com.hsp.complaint.entity.Complaint;
import com.hsp.complaint.entity.ComplaintCategory;
import com.hsp.complaint.entity.EntryKind;
import com.hsp.complaint.entity.RemovedHow;
import com.hsp.complaint.entity.RemovedKind;
import java.util.Map;
import org.springframework.stereotype.Component;

/** The audit rows of complaints (BR-19, design 7.4): ids, codes and numbers. Never a title, a text, a place or a name. */
@Component
class ComplaintAudit {

    private static final String TARGET = "COMPLAINT";

    private final AuditLog audit;

    ComplaintAudit(AuditLog audit) {
        this.audit = audit;
    }

    void raised(Complaint c, int photos) {
        write(AuditAction.COMPLAINT_RAISED, c, Map.of("category", c.getCategory().name(), "about", c.getAbout().name(), "photos", photos));
    }

    /** Assigned, or unassigned when there is no assignee now. */
    void assigned(Complaint c) {
        if (c.getAssigneeMemberId() == null) {
            write(AuditAction.COMPLAINT_UNASSIGNED, c, null);
        } else {
            write(AuditAction.COMPLAINT_ASSIGNED, c, Map.of("assignee", c.getAssigneeMemberId().toString()));
        }
    }

    void workGivenChanged(Complaint c) {
        write(AuditAction.COMPLAINT_WORK_GIVEN_CHANGED, c, null);
    }

    void started(Complaint c) {
        write(AuditAction.COMPLAINT_STARTED, c, null);
    }

    void resolved(Complaint c, boolean targetMet) {
        write(AuditAction.COMPLAINT_RESOLVED, c, Map.of("round", c.getRound(), "targetMet", targetMet));
    }

    void reopened(Complaint c, ActorSide by) {
        write(AuditAction.COMPLAINT_REOPENED, c, Map.of("by", by.name()));
    }

    void categoryChanged(Complaint c, ComplaintCategory old) {
        write(AuditAction.COMPLAINT_CATEGORY_CHANGED, c, Map.of("from", old.name(), "to", c.getCategory().name()));
    }

    void confirmed(Complaint c) {
        write(AuditAction.COMPLAINT_CONFIRMED, c, null);
    }

    /** Closed by HSP, 7 days after "Resolved". */
    void autoClosed(Complaint c) {
        write(AuditAction.COMPLAINT_AUTO_CLOSED, c, null);
    }

    void withdrawn(Complaint c) {
        write(AuditAction.COMPLAINT_WITHDRAWN, c, null);
    }

    /** That he rated, not how. */
    void rated(Complaint c) {
        write(AuditAction.COMPLAINT_RATED, c, null);
    }

    void written(Complaint c, EntryKind kind, int photos) {
        write(kind == EntryKind.NOTE ? AuditAction.COMPLAINT_NOTE_ADDED : AuditAction.COMPLAINT_COMMENT_ADDED, c, Map.of("photos", photos));
    }

    /** What kind of text, and the reason, which is the only free text here; never the text itself (AC-11.4). */
    void textRemoved(Complaint c, RemovedKind kind, String reason) {
        write(AuditAction.COMPLAINT_TEXT_REMOVED, c, Map.of("kind", kind.name(), "reason", TextRules.replaceUnsafe(reason)));
    }

    /** By its author or by the committee; there is no name of a file to write (AC-11.4). */
    void photoRemoved(Complaint c, RemovedHow how, String reason) {
        write(AuditAction.COMPLAINT_PHOTO_REMOVED, c, reason == null ? Map.of("by", how.name()) : Map.of("by", how.name(), "reason", TextRules.replaceUnsafe(reason)));
    }

    /** AC-15.5: how many, and nothing about them. */
    void photosExpired(Complaint c, int photos) {
        write(AuditAction.COMPLAINT_PHOTOS_EXPIRED, c, Map.of("photos", photos));
    }

    private void write(AuditAction action, Complaint c, Map<String, Object> detail) {
        audit.record(action, c.getSocietyId(), new AuditLog.Target(TARGET, c.getId()), detail);
    }
}
