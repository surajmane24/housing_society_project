package com.hsp.notice.service;

import com.hsp.common.db.AdvisoryLock;
import com.hsp.notice.entity.Notice;
import com.hsp.notice.entity.NoticeRead;
import com.hsp.notice.repository.NoticeReadRepository;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The read receipts (F-008 US-11). Nothing here is logged or audited: who read what is personal data (AC-11.10). */
@Service
public class NoticeReadService {

    private final NoticeReadRepository reads;
    private final AdvisoryLock locks;

    public NoticeReadService(NoticeReadRepository reads, AdvisoryLock locks) {
        this.reads = reads;
        this.locks = locks;
    }

    /**
     * The person opened the live notice. The first time makes the receipt, the first time after a content change moves its last time, every other
     * time writes nothing and takes no lock. Two devices at once make one receipt with the earlier time (AC-11.8).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(Notice notice, UUID memberId, Instant now) {
        Instant last = reads.lastReadAt(notice.getId(), memberId).orElse(null);
        Instant changed = notice.getContentChangedAt();
        if (last != null && (changed == null || !last.isBefore(changed))) {
            return;
        }
        locks.lock("notice-read:" + notice.getId() + ":" + memberId);
        NoticeRead known = reads.findByNoticeIdAndMemberId(notice.getId(), memberId).orElse(null);
        if (known == null) {
            reads.save(new NoticeRead(notice.getId(), memberId, now));
        } else if (known.isBefore(changed) && known.getLastReadAt().isBefore(now)) {
            known.readAgain(now);
        }
    }
}
