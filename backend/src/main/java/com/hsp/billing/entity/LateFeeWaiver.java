package com.hsp.billing.entity;

import com.hsp.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.SQLRestriction;

/** The waiver of the whole late fee of one bill (F-005 BR-13): its own row, so the bill itself is never touched. Never changed or removed. */
@Entity
@Table(name = "late_fee_waiver")
@SQLRestriction("deleted_at IS NULL")
public class LateFeeWaiver extends BaseEntity {

    @Column(name = "bill_id", nullable = false, updatable = false)
    private UUID billId;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal amount;

    @Column(name = "reason", nullable = false, length = 200, updatable = false)
    private String reason;

    @Column(name = "waived_at", nullable = false, updatable = false)
    private Instant waivedAt;

    @Column(name = "waived_by_member_id", nullable = false, updatable = false)
    private UUID waivedByMemberId;

    public LateFeeWaiver() {}

    public LateFeeWaiver(UUID billId, BigDecimal amount, String reason, Instant waivedAt, UUID waivedByMemberId) {
        this.billId = billId;
        this.amount = amount;
        this.reason = reason;
        this.waivedAt = waivedAt;
        this.waivedByMemberId = waivedByMemberId;
    }

    public UUID getBillId() { return billId; }
    public BigDecimal getAmount() { return amount; }
    public String getReason() { return reason; }
    public Instant getWaivedAt() { return waivedAt; }
    public UUID getWaivedByMemberId() { return waivedByMemberId; }
}
