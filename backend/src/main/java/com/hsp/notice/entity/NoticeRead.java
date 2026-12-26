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

    /** {@link Notice#getContentVersion()} of the text that was shown then (V26). Never compare times for this: a change has its time before it is committed (B-071). */
    @Column(name = "content_version", nullable = false)
    private long contentVersion;

    protected NoticeRead() {}

    /** @param shown the content version of the notice as this person got it */
    public NoticeRead(UUID noticeId, UUID memberId, long shown, Instant at) {
        this.noticeId = noticeId;
        this.memberId = memberId;
        this.contentVersion = shown;
        this.firstReadAt = at;
        this.lastReadAt = at;
    }

    /** The person got a newer content; a request that started earlier never moves the time back. */
    public void readAgain(long shown, Instant at) {
        this.contentVersion = shown;
        if (at.isAfter(lastReadAt)) {
            this.lastReadAt = at;
        }
    }

    public UUID getNoticeId() { return noticeId; }
    public UUID getMemberId() { return memberId; }
    public Instant getFirstReadAt() { return firstReadAt; }
    public Instant getLastReadAt() { return lastReadAt; }
    public long getContentVersion() { return contentVersion; }

    /** Not the person: a read receipt never goes to a log (AC-11.10). */
    @Override
    public String toString() {
        return "NoticeRead[" + getId() + "]";
    }
}
