package com.hsp.notification.entity;

import com.hsp.common.entity.BaseEntity;
import com.hsp.notification.api.Priority;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.type.SqlTypes;

/**
 * The stored Notification request (glossary "Notification request"; design 0.2): the outbox row a feature writes in its own
 * transaction. Written only by {@code NotificationStore} ({@code INSERT ... ON CONFLICT DO NOTHING}); the processor reads it and
 * sets the outcome. The Recipient rule and the Values are JSON (secret Values are never stored, trap 8).
 */
@Entity
@Table(name = "notification_request")
@SQLRestriction("deleted_at IS NULL")
public class NotificationRequestRecord extends BaseEntity {

    @Column(name = "type", length = 40, nullable = false, updatable = false)
    private String type;

    @Column(name = "request_key", length = 120, nullable = false, updatable = false)
    private String requestKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "priority", length = 10, nullable = false, updatable = false)
    private Priority priority;

    @Column(name = "source_kind", length = 30, updatable = false)
    private String sourceKind;

    @Column(name = "source_id", updatable = false)
    private UUID sourceId;

    @Column(name = "flat_id", updatable = false)
    private UUID flatId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "recipient_rule", nullable = false, updatable = false, columnDefinition = "jsonb")
    private String recipientRule;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "placeholder_values", nullable = false, columnDefinition = "jsonb")
    private String placeholderValues;

    @Column(name = "transient_values", nullable = false, updatable = false)
    private boolean transientValues;

    @Column(name = "not_before", nullable = false)
    private Instant notBefore;

    @Column(name = "requested_by_member_id", updatable = false)
    private UUID requestedByMemberId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 10, nullable = false)
    private RequestStatus status;

    @Column(name = "recipient_count")
    private Integer recipientCount;

    @Column(name = "failure_code", length = 40)
    private String failureCode;

    @Column(name = "processed_at")
    private Instant processedAt;

    protected NotificationRequestRecord() {}

    public String getType() {
        return type;
    }

    public String getRequestKey() {
        return requestKey;
    }

    public Priority getPriority() {
        return priority;
    }

    public String getSourceKind() {
        return sourceKind;
    }

    public UUID getSourceId() {
        return sourceId;
    }

    public UUID getFlatId() {
        return flatId;
    }

    public String getRecipientRule() {
        return recipientRule;
    }

    public String getPlaceholderValues() {
        return placeholderValues;
    }

    public boolean isTransientValues() {
        return transientValues;
    }

    public Instant getNotBefore() {
        return notBefore;
    }

    public UUID getRequestedByMemberId() {
        return requestedByMemberId;
    }

    public RequestStatus getStatus() {
        return status;
    }

    public Integer getRecipientCount() {
        return recipientCount;
    }

    public String getFailureCode() {
        return failureCode;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }

    /**
     * The request was expanded into {@code recipients} Notifications. OBS-2 (Manager ruling 4e): its Values (amounts, names) are
     * cleared, the texts live in the Notifications; nothing reads the Values of a DONE request (the same key again answers from the
     * Notifications). PENDING and FAILED requests keep them (a FAILED one may be set back to PENDING, README runbook).
     */
    public void markDone(int recipients, Instant at) {
        this.status = RequestStatus.DONE;
        this.recipientCount = recipients;
        this.failureCode = null;
        this.processedAt = at;
        this.placeholderValues = "{}";
    }

    /**
     * Manager ruling 4b (SEC-2): a server that does not know the type, Recipient rule kind or Value kind (a newer version wrote it)
     * leaves the request PENDING and looks again at {@code next}, so a newer server can take it during a rolling deployment.
     */
    public void deferUntil(Instant next) {
        this.notBefore = next;
    }

    /** The request could not be processed; nothing of it was created (AC-1.4). */
    public void markFailed(String code, Instant at) {
        this.status = RequestStatus.FAILED;
        this.recipientCount = 0;
        this.failureCode = code;
        this.processedAt = at;
    }
}
