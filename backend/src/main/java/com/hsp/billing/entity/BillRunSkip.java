package com.hsp.billing.entity;

import com.hsp.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** A flat that a run left out, with the reason. */
@Entity
@Table(name = "bill_run_skip")
@SQLRestriction("deleted_at IS NULL")
public class BillRunSkip extends BaseEntity {

    @Column(name = "bill_run_id", nullable = false, updatable = false)
    private java.util.UUID billRunId;

    @Column(name = "flat_id", nullable = false, updatable = false)
    private java.util.UUID flatId;

    @Column(name = "flat_label", length = 30, nullable = false)
    private String flatLabel;

    /** Made by the database from the label: its natural order (V42, B-043). */
    @Column(name = "flat_label_sort", insertable = false, updatable = false)
    private String flatLabelSort;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason", length = 30, nullable = false)
    private SkipReason reason;

    public BillRunSkip() {}

    public java.util.UUID getBillRunId() {
        return billRunId;
    }

    public void setBillRunId(java.util.UUID billRunId) {
        this.billRunId = billRunId;
    }

    public java.util.UUID getFlatId() {
        return flatId;
    }

    public void setFlatId(java.util.UUID flatId) {
        this.flatId = flatId;
    }

    public String getFlatLabel() {
        return flatLabel;
    }

    public void setFlatLabel(String flatLabel) {
        this.flatLabel = flatLabel;
    }

    public SkipReason getReason() {
        return reason;
    }

    public void setReason(SkipReason reason) {
        this.reason = reason;
    }
}
