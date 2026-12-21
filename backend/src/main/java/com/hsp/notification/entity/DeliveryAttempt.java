package com.hsp.notification.entity;

import com.hsp.common.entity.BaseEntity;
import com.hsp.notification.api.DeliveryReason;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.SQLRestriction;

/**
 * Glossary "Delivery attempt": time, result and reason code only, never a text, an address or a token (AC-8.7). Written by
 * {@code NotificationStore} (started at the claim, finished with the result); read-only here.
 */
@Entity
@Table(name = "delivery_attempt")
@SQLRestriction("deleted_at IS NULL")
public class DeliveryAttempt extends BaseEntity {

    @Column(name = "delivery_id", nullable = false, updatable = false, insertable = false)
    private UUID deliveryId;

    @Column(name = "device_registration_id", updatable = false, insertable = false)
    private UUID deviceRegistrationId;

    @Column(name = "started_at", nullable = false, updatable = false, insertable = false)
    private Instant startedAt;

    @Column(name = "finished_at", updatable = false, insertable = false)
    private Instant finishedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "result", length = 20, updatable = false, insertable = false)
    private AttemptResult result;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason", length = 30, updatable = false, insertable = false)
    private DeliveryReason reason;

    protected DeliveryAttempt() {}

    public UUID getDeliveryId() {
        return deliveryId;
    }

    public UUID getDeviceRegistrationId() {
        return deviceRegistrationId;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }

    public AttemptResult getResult() {
        return result;
    }

    public DeliveryReason getReason() {
        return reason;
    }
}
