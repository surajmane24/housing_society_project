package com.hsp.billing.entity;

import com.hsp.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.SQLRestriction;

/** Money of one credit used for one part of one due (ADR-015). Never changed or split, only released once as a whole. */
@Entity
@Table(name = "money_allocation")
@SQLRestriction("deleted_at IS NULL")
public class MoneyAllocation extends BaseEntity {

    @Column(name = "flat_id", nullable = false, updatable = false)
    private UUID flatId;

    @Column(name = "credit_id", nullable = false, updatable = false)
    private UUID creditId;

    @Column(name = "due_id", nullable = false, updatable = false)
    private UUID dueId;

    @Column(name = "payment_id", updatable = false)
    private UUID paymentId;

    @Column(name = "bill_id", updatable = false)
    private UUID billId;

    @Enumerated(EnumType.STRING)
    @Column(name = "part", nullable = false, length = 10, updatable = false)
    private AllocationPart part;

    @Enumerated(EnumType.STRING)
    @Column(name = "origin", nullable = false, length = 10, updatable = false)
    private AllocationOrigin origin;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal amount;

    @Column(name = "released_at")
    private Instant releasedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "release_reason", length = 20)
    private ReleaseReason releaseReason;

    public MoneyAllocation() {}

    public MoneyAllocation(FlatCredit credit, FlatDue due, AllocationPart part, AllocationOrigin origin, BigDecimal amount) {
        this.flatId = due.getFlatId();
        this.creditId = credit.getId();
        this.dueId = due.getId();
        this.paymentId = credit.getPaymentId();
        this.billId = due.getBillId();
        this.part = part;
        this.origin = origin;
        this.amount = amount;
    }

    public void release(ReleaseReason reason, Instant at) {
        this.releaseReason = reason;
        this.releasedAt = at;
    }

    public boolean isReleased() {
        return releasedAt != null;
    }

    public UUID getFlatId() {
        return flatId;
    }

    public UUID getCreditId() {
        return creditId;
    }

    public UUID getDueId() {
        return dueId;
    }

    public UUID getPaymentId() {
        return paymentId;
    }

    public UUID getBillId() {
        return billId;
    }

    public AllocationPart getPart() {
        return part;
    }

    public AllocationOrigin getOrigin() {
        return origin;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public Instant getReleasedAt() {
        return releasedAt;
    }

    public ReleaseReason getReleaseReason() {
        return releaseReason;
    }
}
