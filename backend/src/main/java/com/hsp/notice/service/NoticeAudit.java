package com.hsp.notice.service;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.storage.AttachResult;
import com.hsp.common.storage.StoredFileInfo;
import com.hsp.common.text.TextRules;
import com.hsp.notice.entity.Notice;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * The audit rows of notices (BR-18, design 7.4). A row never holds the title, the text or a file name: a changed field is only named. The one
 * free text is the reason of a withdrawal.
 */
@Component
public class NoticeAudit {

    private static final String TARGET = "NOTICE";
    private final AuditLog audit;

    public NoticeAudit(AuditLog audit) {
        this.audit = audit;
    }

    void created(Notice n, int files) {
        write(AuditAction.NOTICE_CREATED, n, details("category", n.getCategory().name(), "files", files));
    }

    void draftDeleted(Notice n, int filesRemoved) {
        write(AuditAction.NOTICE_DRAFT_DELETED, n, details("filesRemoved", filesRemoved));
    }

    /** @param fields the names of the changed fields */
    void changed(Notice n, List<String> fields, AttachResult files) {
        write(AuditAction.NOTICE_CHANGED, n, details("fields", fields, "filesAdded", files.added(), "filesRemoved", files.removed()));
    }

    /** @param readers how many people can read it at this moment, the publisher too */
    void published(Notice n, int files, int readers) {
        write(AuditAction.NOTICE_PUBLISHED, n, details("urgent", n.isUrgent(), "files", files, "readers", readers));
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

    void fileRemoved(Notice n, StoredFileInfo file) {
        write(AuditAction.NOTICE_FILE_REMOVED, n, details("kind", file.kind().name(), "position", file.position()));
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
