package com.hsp.notice.entity;

import com.hsp.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.SQLRestriction;

/** The read receipt: this person opened this notice (F-008 BR-14, V23). One per person and notice; nothing about a device or a place. */
@Entity
@Table(name = "notice_read")
@SQLRestriction("deleted_at IS NULL")
public class NoticeRead extends BaseEntity {

    @Column(name = "notice_id", nullable = false, updatable = false)
    private UUID noticeId;

    @Column(name = "member_id", nullable = false, updatable = false)
    private UUID memberId;

    /** The first opening; never changed (AC-11.3, AC-11.8). */
    @Column(name = "first_read_at", nullable = false, updatable = false)
    private Instant firstReadAt;

    /** The newest opening that counts: moved only by the first opening after a content change (AC-11.3). */
    @Column(name = "last_read_at", nullable = false)
    private Instant lastReadAt;

    protected NoticeRead() {}

    public NoticeRead(UUID noticeId, UUID memberId, Instant at) {
        this.noticeId = noticeId;
        this.memberId = memberId;
        this.firstReadAt = at;
        this.lastReadAt = at;
    }

    /** True when the content of the notice changed after the newest opening. */
    public boolean isBefore(Instant contentChangedAt) {
        return contentChangedAt != null && lastReadAt.isBefore(contentChangedAt);
    }

    public void readAgain(Instant at) {
        this.lastReadAt = at;
    }

    public UUID getNoticeId() { return noticeId; }
    public UUID getMemberId() { return memberId; }
    public Instant getFirstReadAt() { return firstReadAt; }
    public Instant getLastReadAt() { return lastReadAt; }

    /** Not the person: a read receipt never goes to a log (AC-11.10). */
    @Override
    public String toString() {
        return "NoticeRead[" + getId() + "]";
    }
}
