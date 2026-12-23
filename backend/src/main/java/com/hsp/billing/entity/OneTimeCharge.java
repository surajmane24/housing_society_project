package com.hsp.billing.entity;

import com.hsp.common.entity.BaseEntity;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.SQLRestriction;

/**
 * One decision to charge an amount once (F-006 design 4.1, ADR-013 amended 2026-12-23). Its flats are its bills ({@code Bill.oneTimeChargeId}).
 * It is never changed after it is issued; only {@link #cancel} sets the three "whole charge cancelled" columns. Whether it is cancelled, its
 * live total and what is outstanding are read from the bills and the ledger, never stored here (C-3).
 */
@Entity
@Table(name = "one_time_charge")
@SQLRestriction("deleted_at IS NULL")
public class OneTimeCharge extends BaseEntity {

    @Column(name = "title", nullable = false, length = 60, updatable = false)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 20, updatable = false)
    private ChargeCategory category;

    @Column(name = "description", length = 200, updatable = false)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "method", nullable = false, length = 20, updatable = false)
    private ChargeMethod method;

    @Column(name = "rate", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal rate;

    @Enumerated(EnumType.STRING)
    @Column(name = "applies_to", nullable = false, length = 20, updatable = false)
    private AppliesTo appliesTo;

    @Column(name = "charge_date", nullable = false, updatable = false)
    private LocalDate chargeDate;

    @Column(name = "due_date", nullable = false, updatable = false)
    private LocalDate dueDate;

    @Column(name = "flat_count", nullable = false, updatable = false)
    private int flatCount;

    @Column(name = "total", nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal total;

    @Column(name = "issued_at", nullable = false, updatable = false)
    private Instant issuedAt;

    @Column(name = "issued_by_member_id", nullable = false, updatable = false)
    private UUID issuedByMemberId;

    /** The {@code Idempotency-Key} of the form (AC-2.4); unique per society. */
    @Column(name = "request_key", nullable = false, updatable = false)
    private UUID requestKey;

    @Column(name = "request_hash", nullable = false, length = 64, updatable = false)
    private String requestHash;

    @Column(name = "cancel_reason", length = 200)
    private String cancelReason;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancelled_by_member_id")
    private UUID cancelledByMemberId;

    public OneTimeCharge() {}

    /** The whole charge was cancelled in one action (AC-5.3); its bills are cancelled by the caller in the same transaction. */
    public void cancel(String reason, Instant at, UUID memberId) {
        if (cancelledAt != null) {
            throw new HspException(ErrorCode.CHARGE_ALREADY_CANCELLED, "Charge already cancelled");
        }
        this.cancelReason = reason;
        this.cancelledAt = at;
        this.cancelledByMemberId = memberId;
    }

    public String getTitle() { return title; }
    public void setTitle(String v) { this.title = v; }
    public ChargeCategory getCategory() { return category; }
    public void setCategory(ChargeCategory v) { this.category = v; }
    public String getDescription() { return description; }
    public void setDescription(String v) { this.description = v; }
    public ChargeMethod getMethod() { return method; }
    public void setMethod(ChargeMethod v) { this.method = v; }
    public BigDecimal getRate() { return rate; }
    public void setRate(BigDecimal v) { this.rate = v; }
    public AppliesTo getAppliesTo() { return appliesTo; }
    public void setAppliesTo(AppliesTo v) { this.appliesTo = v; }
    public LocalDate getChargeDate() { return chargeDate; }
    public void setChargeDate(LocalDate v) { this.chargeDate = v; }
    public LocalDate getDueDate() { return dueDate; }
    public void setDueDate(LocalDate v) { this.dueDate = v; }
    public int getFlatCount() { return flatCount; }
    public void setFlatCount(int v) { this.flatCount = v; }
    public BigDecimal getTotal() { return total; }
    public void setTotal(BigDecimal v) { this.total = v; }
    public Instant getIssuedAt() { return issuedAt; }
    public void setIssuedAt(Instant v) { this.issuedAt = v; }
    public UUID getIssuedByMemberId() { return issuedByMemberId; }
    public void setIssuedByMemberId(UUID v) { this.issuedByMemberId = v; }
    public UUID getRequestKey() { return requestKey; }
    public void setRequestKey(UUID v) { this.requestKey = v; }
    public String getRequestHash() { return requestHash; }
    public void setRequestHash(String v) { this.requestHash = v; }
    public String getCancelReason() { return cancelReason; }
    public Instant getCancelledAt() { return cancelledAt; }
    public UUID getCancelledByMemberId() { return cancelledByMemberId; }
}
