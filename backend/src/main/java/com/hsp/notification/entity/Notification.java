package com.hsp.notification.entity;

import com.hsp.common.entity.BaseEntity;
import com.hsp.notification.api.Priority;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;
import org.hibernate.annotations.SQLRestriction;

/**
 * Glossary "Notification": one message for one Recipient from one Notification request (at most one per request and Recipient:
 * {@code ux_notification_recipient}). Title and body in the Recipient's language at creation (E-13). Kept 90 days (BR-16).
 */
@Entity
@Table(name = "notification")
@SQLRestriction("deleted_at IS NULL")
public class Notification extends BaseEntity {

    @Column(name = "request_id", nullable = false, updatable = false)
    private UUID requestId;

    @Column(name = "type", length = 40, nullable = false, updatable = false)
    private String type;

    @Column(name = "category", length = 40, nullable = false, updatable = false)
    private String category;

    @Enumerated(EnumType.STRING)
    @Column(name = "priority", length = 10, nullable = false, updatable = false)
    private Priority priority;

    @Column(name = "recipient_member_id", nullable = false, updatable = false)
    private UUID recipientMemberId;

    @Column(name = "flat_id", updatable = false)
    private UUID flatId;

    @Column(name = "source_kind", length = 30, updatable = false)
    private String sourceKind;

    @Column(name = "source_id", updatable = false)
    private UUID sourceId;

    @Column(name = "language", length = 5, nullable = false, updatable = false)
    private String language;

    @Column(name = "title", length = 300, nullable = false, updatable = false)
    private String title;

    @Column(name = "body", length = 4000, nullable = false, updatable = false)
    private String body;

    protected Notification() {}

    public Notification(UUID requestId, String type, String category, Priority priority, UUID recipientMemberId, UUID flatId,
            String sourceKind, UUID sourceId, String language, String title, String body) {
        this.requestId = requestId;
        this.type = type;
        this.category = category;
        this.priority = priority;
        this.recipientMemberId = recipientMemberId;
        this.flatId = flatId;
        this.sourceKind = sourceKind;
        this.sourceId = sourceId;
        this.language = language;
        this.title = title;
        this.body = body;
    }

    public UUID getRequestId() {
        return requestId;
    }

    public String getType() {
        return type;
    }

    public String getCategory() {
        return category;
    }

    public Priority getPriority() {
        return priority;
    }

    public UUID getRecipientMemberId() {
        return recipientMemberId;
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

    public String getLanguage() {
        return language;
    }

    public String getTitle() {
        return title;
    }

    public String getBody() {
        return body;
    }
}
