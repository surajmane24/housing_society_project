package com.hsp.notification.entity;

import com.hsp.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.SQLRestriction;

/**
 * Glossary "Inbox item": the in-app copy of a Notification (BR-3), Unread or Read. Keeps its own text: it lives 12 months, its
 * Notification only 90 days ({@code notification_id} becomes null then).
 */
@Entity
@Table(name = "inbox_item")
@SQLRestriction("deleted_at IS NULL")
public class InboxItem extends BaseEntity {

    @Column(name = "notification_id", updatable = false)
    private UUID notificationId;

    @Column(name = "recipient_member_id", nullable = false, updatable = false)
    private UUID recipientMemberId;

    @Column(name = "type", length = 40, nullable = false, updatable = false)
    private String type;

    @Column(name = "category", length = 40, nullable = false, updatable = false)
    private String category;

    @Column(name = "flat_id", updatable = false)
    private UUID flatId;

    @Column(name = "source_kind", length = 30, updatable = false)
    private String sourceKind;

    @Column(name = "source_id", updatable = false)
    private UUID sourceId;

    @Column(name = "title", length = 300, nullable = false, updatable = false)
    private String title;

    @Column(name = "body", length = 4000, nullable = false, updatable = false)
    private String body;

    @Column(name = "read_at")
    private Instant readAt;

    /** R-6a (V19): copied from the Notification; read by the inbox filter for relation-bound Categories. */
    @Column(name = "audience_relations", length = 40, nullable = false, updatable = false)
    private String audienceRelations = "";

    protected InboxItem() {}

    public InboxItem(Notification n) {
        this.notificationId = n.getId();
        this.recipientMemberId = n.getRecipientMemberId();
        this.type = n.getType();
        this.category = n.getCategory();
        this.flatId = n.getFlatId();
        this.sourceKind = n.getSourceKind();
        this.sourceId = n.getSourceId();
        this.title = n.getTitle();
        this.body = n.getBody();
        this.audienceRelations = n.getAudienceRelations();
    }

    public String getAudienceRelations() {
        return audienceRelations;
    }

    public UUID getNotificationId() {
        return notificationId;
    }

    public UUID getRecipientMemberId() {
        return recipientMemberId;
    }

    public String getType() {
        return type;
    }

    public String getCategory() {
        return category;
    }

    public UUID getFlatId() {
        return flatId;
    }

    public String getSourceKind() {
        return sourceKind;
    }

    public UUID getSourceId() {
        return sourceId;
    }

    public String getTitle() {
        return title;
    }

    public String getBody() {
        return body;
    }

    public Instant getReadAt() {
        return readAt;
    }

    public boolean isRead() {
        return readAt != null;
    }

    /** Idempotent: the first read time stays (N4). */
    public void markRead(Instant at) {
        if (readAt == null) {
            readAt = at;
        }
    }
}
