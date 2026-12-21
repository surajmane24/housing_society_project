package com.hsp.notification.entity;

import com.hsp.common.entity.BaseEntity;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.api.DeliveryStatus;
import com.hsp.notification.api.Priority;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.SQLRestriction;

/**
 * Glossary "Delivery": one Notification on one external Channel (at most one per Channel, {@code ux_delivery_channel}). Made by
 * the processor; claimed, retried and finished by {@code NotificationStore} with {@code FOR UPDATE SKIP LOCKED} (design 5.4), so
 * the state columns are read-only here.
 */
@Entity
@Table(name = "delivery")
@SQLRestriction("deleted_at IS NULL")
public class Delivery extends BaseEntity {

    @Column(name = "notification_id", nullable = false, updatable = false)
    private UUID notificationId;

    @Column(name = "recipient_member_id", nullable = false, updatable = false)
    private UUID recipientMemberId;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel", length = 10, nullable = false, updatable = false)
    private Channel channel;

    @Enumerated(EnumType.STRING)
    @Column(name = "priority", length = 10, nullable = false, updatable = false)
    private Priority priority;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 10, nullable = false, updatable = false)
    private DeliveryStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason", length = 30, updatable = false)
    private DeliveryReason reason;

    @Column(name = "title", length = 300, updatable = false)
    private String title;

    @Column(name = "body", length = 8000, updatable = false)
    private String body;

    @Column(name = "address_masked", length = 260, updatable = false)
    private String addressMasked;

    @Column(name = "next_attempt_at", updatable = false)
    private Instant nextAttemptAt;

    @Column(name = "claimed_until", updatable = false)
    private Instant claimedUntil;

    @Column(name = "attempt_count", nullable = false, updatable = false)
    private short attemptCount;

    @Column(name = "sent_at", updatable = false)
    private Instant sentAt;

    @Column(name = "finished_at", updatable = false)
    private Instant finishedAt;

    protected Delivery() {}

    private Delivery(Notification n, Channel channel, DeliveryStatus status, DeliveryReason reason, String title, String body,
            String addressMasked, Instant nextAttemptAt, Instant finishedAt) {
        this.notificationId = n.getId();
        this.recipientMemberId = n.getRecipientMemberId();
        this.channel = channel;
        this.priority = n.getPriority();
        this.status = status;
        this.reason = reason;
        this.title = title;
        this.body = body;
        this.addressMasked = addressMasked;
        this.nextAttemptAt = nextAttemptAt;
        this.finishedAt = finishedAt;
    }

    /** A Delivery waiting to be sent ({@code QUEUED}) or to the end of quiet hours ({@code HELD}) from {@code at}. */
    public static Delivery waiting(Notification n, Channel channel, DeliveryStatus status, String title, String body, String addressMasked,
            Instant at) {
        if (!status.isWaiting()) {
            throw new IllegalArgumentException("not a waiting status: " + status);
        }
        return new Delivery(n, channel, status, null, title, body, addressMasked, at, null);
    }

    /** A Delivery not sent on purpose, with its reason (AC-8.1). */
    public static Delivery skipped(Notification n, Channel channel, DeliveryReason reason, String title, String body, Instant at) {
        return new Delivery(n, channel, DeliveryStatus.SKIPPED, reason, title, body, null, null, at);
    }

    public UUID getNotificationId() {
        return notificationId;
    }

    public UUID getRecipientMemberId() {
        return recipientMemberId;
    }

    public Channel getChannel() {
        return channel;
    }

    public Priority getPriority() {
        return priority;
    }

    public DeliveryStatus getStatus() {
        return status;
    }

    public DeliveryReason getReason() {
        return reason;
    }

    public String getTitle() {
        return title;
    }

    public String getBody() {
        return body;
    }

    public String getAddressMasked() {
        return addressMasked;
    }

    public Instant getNextAttemptAt() {
        return nextAttemptAt;
    }

    public Instant getClaimedUntil() {
        return claimedUntil;
    }

    public int getAttemptCount() {
        return attemptCount;
    }

    public Instant getSentAt() {
        return sentAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }
}
