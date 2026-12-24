package com.hsp.notice.service;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.text.TextRules;
import com.hsp.notice.entity.Notice;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * The audit rows of notices (BR-18, design 7.4). A row never holds the title, the text or a file name: a changed field is only named. The one
 * free text is the reason of a withdrawal. The numbers of files are 0 until T-19.
 */
@Component
public class NoticeAudit {

    private static final String TARGET = "NOTICE";
    private final AuditLog audit;

    public NoticeAudit(AuditLog audit) {
        this.audit = audit;
    }

    void created(Notice n) {
        write(AuditAction.NOTICE_CREATED, n, details("category", n.getCategory().name(), "files", 0));
    }

    void draftDeleted(Notice n) {
        write(AuditAction.NOTICE_DRAFT_DELETED, n, details("filesRemoved", 0));
    }

    /** @param fields the names of the changed fields */
    void changed(Notice n, List<String> fields) {
        write(AuditAction.NOTICE_CHANGED, n, details("fields", fields, "filesAdded", 0, "filesRemoved", 0));
    }

    /** @param readers how many people can read it at this moment, the publisher too */
    void published(Notice n, int readers) {
        write(AuditAction.NOTICE_PUBLISHED, n, details("urgent", n.isUrgent(), "files", 0, "readers", readers));
    }

    void pinned(Notice n) {
        write(AuditAction.NOTICE_PINNED, n, Map.of());
    }

    void unpinned(Notice n) {
        write(AuditAction.NOTICE_UNPINNED, n, Map.of());
    }

    void withdrawn(Notice n) {
        write(AuditAction.NOTICE_WITHDRAWN, n, Map.of("reason", TextRules.neutralise(n.getWithdrawReason(), false).text()));
    }

    private static Map<String, Object> details(Object... pairs) {
        Map<String, Object> d = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            d.put((String) pairs[i], pairs[i + 1]);
        }
        return d;
    }

    private void write(AuditAction action, Notice n, Map<String, Object> detail) {
        audit.record(action, n.getSocietyId(), new AuditLog.Target(TARGET, n.getId()), detail);
    }
}
