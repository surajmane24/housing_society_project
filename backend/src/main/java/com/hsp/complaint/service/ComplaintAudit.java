package com.hsp.complaint.service;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.complaint.entity.Complaint;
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

    private void write(AuditAction action, Complaint c, Map<String, Object> detail) {
        audit.record(action, c.getSocietyId(), new AuditLog.Target(TARGET, c.getId()), detail);
    }
}
