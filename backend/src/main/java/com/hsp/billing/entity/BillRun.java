package com.hsp.billing.entity;

import com.hsp.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** One run of the bill generation, done or failed (design 4.5). */
@Entity
@Table(name = "bill_run")
@SQLRestriction("deleted_at IS NULL")
public class BillRun extends BaseEntity {

    @Column(name = "billing_month", nullable = false)
    private java.time.LocalDate billingMonth;

    @Enumerated(EnumType.STRING)
    @Column(name = "trigger_kind", length = 10, nullable = false)
    private BillRunTrigger triggerKind;

    @Column(name = "started_by_member_id")
    private java.util.UUID startedByMemberId;

    @Column(name = "started_at", nullable = false)
    private java.time.Instant startedAt;

    @Column(name = "finished_at", nullable = false)
    private java.time.Instant finishedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 10, nullable = false)
    private BillRunStatus status;

    @Column(name = "failure_code", length = 40)
    private String failureCode;

    @Column(name = "failure_flat_label", length = 30)
    private String failureFlatLabel;

    @Column(name = "bills_made", nullable = false)
    private int billsMade;

    @Column(name = "flats_skipped", nullable = false)
    private int flatsSkipped;

    @Column(name = "flats_already_billed", nullable = false)
    private int flatsAlreadyBilled;

    @Column(name = "total", nullable = false)
    private java.math.BigDecimal total;

    public BillRun() {}

    public java.time.LocalDate getBillingMonth() {
        return billingMonth;
    }

    public void setBillingMonth(java.time.LocalDate billingMonth) {
        this.billingMonth = billingMonth;
    }

    public BillRunTrigger getTriggerKind() {
        return triggerKind;
    }

    public void setTriggerKind(BillRunTrigger triggerKind) {
        this.triggerKind = triggerKind;
    }

    public java.util.UUID getStartedByMemberId() {
        return startedByMemberId;
    }

    public void setStartedByMemberId(java.util.UUID startedByMemberId) {
        this.startedByMemberId = startedByMemberId;
    }

    public java.time.Instant getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(java.time.Instant startedAt) {
        this.startedAt = startedAt;
    }

    public java.time.Instant getFinishedAt() {
        return finishedAt;
    }

    public void setFinishedAt(java.time.Instant finishedAt) {
        this.finishedAt = finishedAt;
    }

    public BillRunStatus getStatus() {
        return status;
    }

    public void setStatus(BillRunStatus status) {
        this.status = status;
    }

    public String getFailureCode() {
        return failureCode;
    }

    public void setFailureCode(String failureCode) {
        this.failureCode = failureCode;
    }

    public String getFailureFlatLabel() {
        return failureFlatLabel;
    }

    public void setFailureFlatLabel(String failureFlatLabel) {
        this.failureFlatLabel = failureFlatLabel;
    }

    public int getBillsMade() {
        return billsMade;
    }

    public void setBillsMade(int billsMade) {
        this.billsMade = billsMade;
    }

    public int getFlatsSkipped() {
        return flatsSkipped;
    }

    public void setFlatsSkipped(int flatsSkipped) {
        this.flatsSkipped = flatsSkipped;
    }

    public int getFlatsAlreadyBilled() {
        return flatsAlreadyBilled;
    }

    public void setFlatsAlreadyBilled(int flatsAlreadyBilled) {
        this.flatsAlreadyBilled = flatsAlreadyBilled;
    }

    public java.math.BigDecimal getTotal() {
        return total;
    }

    public void setTotal(java.math.BigDecimal total) {
        this.total = total;
    }
}
