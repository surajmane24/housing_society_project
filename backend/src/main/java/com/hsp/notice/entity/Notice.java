package com.hsp.notice.entity;

import com.hsp.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.SQLRestriction;

/**
 * One notice of the committee (F-008 requirements 5.1, V23). Title and text are plain text and never read as HTML. The methods below only
 * write; whether they are allowed is decided before, under {@code NoticeLock}, by {@code NoticeCommandService}. The database checks the shape
 * of every status.
 */
@Entity
@Table(name = "notice")
@SQLRestriction("deleted_at IS NULL")
public class Notice extends BaseEntity {

    @Column(name = "title", nullable = false, length = 120)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 30)
    private NoticeCategory category;

    @Column(name = "body", nullable = false, columnDefinition = "text")
    private String body;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private NoticeStatus status = NoticeStatus.DRAFT;

    /** Fixed at publishing (AC-4.7). */
    @Column(name = "urgent", nullable = false)
    private boolean urgent;

    /** The last day the notice is live, in Asia/Kolkata; null = no last day (BR-10). */
    @Column(name = "show_until")
    private LocalDate showUntil;

    @Column(name = "pinned_at")
    private Instant pinnedAt;

    @Column(name = "created_by_member_id", nullable = false, updatable = false)
    private UUID createdByMemberId;

    @Column(name = "changed_by_member_id")
    private UUID changedByMemberId;

    @Column(name = "changed_at")
    private Instant changedAt;

    /** The last change of title, text or files after publishing: "Updated" (AC-6.2). */
    @Column(name = "content_changed_at")
    private Instant contentChangedAt;

    /** How often title, text or files changed after publishing (V26); a read receipt keeps the one that was shown. */
    @Column(name = "content_version", nullable = false)
    private long contentVersion;

    @Column(name = "published_by_member_id")
    private UUID publishedByMemberId;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "withdrawn_by_member_id")
    private UUID withdrawnByMemberId;

    @Column(name = "withdrawn_at")
    private Instant withdrawnAt;

    @Column(name = "withdraw_reason", length = 200)
    private String withdrawReason;

    /** The {@code Idempotency-Key} of the form (AC-2.7); unique per society. */
    @Column(name = "request_key", nullable = false, updatable = false)
    private UUID requestKey;

    @Column(name = "request_hash", nullable = false, updatable = false, length = 64)
    private String requestHash;

    protected Notice() {}

    /** A new draft; call {@link #setFields} before it is stored. */
    public Notice(UUID createdBy, UUID requestKey, String requestHash) {
        this.createdByMemberId = createdBy;
        this.requestKey = requestKey;
        this.requestHash = requestHash;
    }

    /** The cleaned and checked values of the form. */
    public void setFields(String newTitle, NoticeCategory newCategory, String newBody, LocalDate newShowUntil) {
        this.title = newTitle;
        this.category = newCategory;
        this.body = newBody;
        this.showUntil = newShowUntil;
    }

    /** @param content the title, the text or the files of a published notice changed, so everybody reads "Updated" */
    public void changed(boolean content, UUID memberId, Instant at) {
        this.changedByMemberId = memberId;
        this.changedAt = at;
        if (content) {
            this.contentChangedAt = at;
            this.contentVersion++;
        }
    }

    public void publish(boolean asUrgent, UUID memberId, Instant at) {
        this.status = NoticeStatus.PUBLISHED;
        this.urgent = asUrgent;
        this.publishedByMemberId = memberId;
        this.publishedAt = at;
    }

    public void pin(Instant at) {
        this.pinnedAt = at;
    }

    public void unpin() {
        this.pinnedAt = null;
    }

    public void withdraw(String reason, UUID memberId, Instant at) {
        this.status = NoticeStatus.WITHDRAWN;
        this.withdrawReason = reason;
        this.withdrawnByMemberId = memberId;
        this.withdrawnAt = at;
        this.pinnedAt = null;
    }

    /**
     * The state on a day; with {@code NoticeRepository.LIVE} the only place that works out "Expired" (design D-5).
     *
     * @param today the day in Asia/Kolkata at this request ({@code BusinessTime.today(clock)})
     */
    public NoticeState stateOn(LocalDate today) {
        return switch (status) {
            case DRAFT -> NoticeState.DRAFT;
            case WITHDRAWN -> NoticeState.WITHDRAWN;
            case PUBLISHED -> showUntil != null && showUntil.isBefore(today) ? NoticeState.EXPIRED : NoticeState.PUBLISHED;
        };
    }

    /** A pin counts only while the notice is live (AC-5.8). */
    public boolean isPinnedOn(LocalDate today) {
        return pinnedAt != null && stateOn(today) == NoticeState.PUBLISHED;
    }

    public String getTitle() { return title; }
    public NoticeCategory getCategory() { return category; }
    public String getBody() { return body; }
    public NoticeStatus getStatus() { return status; }
    public boolean isUrgent() { return urgent; }
    public LocalDate getShowUntil() { return showUntil; }
    public Instant getPinnedAt() { return pinnedAt; }
    public UUID getCreatedByMemberId() { return createdByMemberId; }
    public UUID getChangedByMemberId() { return changedByMemberId; }
    public Instant getChangedAt() { return changedAt; }
    public Instant getContentChangedAt() { return contentChangedAt; }
    public long getContentVersion() { return contentVersion; }
    public UUID getPublishedByMemberId() { return publishedByMemberId; }
    public Instant getPublishedAt() { return publishedAt; }
    public UUID getWithdrawnByMemberId() { return withdrawnByMemberId; }
    public Instant getWithdrawnAt() { return withdrawnAt; }
    public String getWithdrawReason() { return withdrawReason; }
    public UUID getRequestKey() { return requestKey; }
    public String getRequestHash() { return requestHash; }

    /** The id only: no title, text or reason may end up in a log (design 5.4). */
    @Override
    public String toString() {
        return "Notice[" + getId() + "]";
    }
}
