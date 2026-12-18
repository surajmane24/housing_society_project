package com.hsp.billing.entity;

import com.hsp.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** A flat chosen for a head that applies to selected flats, with the units for Per unit heads. */
@Entity
@Table(name = "charge_head_flat")
@SQLRestriction("deleted_at IS NULL")
public class ChargeHeadFlat extends BaseEntity {

    @Column(name = "charge_head_id", nullable = false, updatable = false)
    private java.util.UUID chargeHeadId;

    @Column(name = "flat_id", nullable = false, updatable = false)
    private java.util.UUID flatId;

    @Column(name = "units")
    private Short units;

    public ChargeHeadFlat() {}

    public java.util.UUID getChargeHeadId() {
        return chargeHeadId;
    }

    public void setChargeHeadId(java.util.UUID chargeHeadId) {
        this.chargeHeadId = chargeHeadId;
    }

    public java.util.UUID getFlatId() {
        return flatId;
    }

    public void setFlatId(java.util.UUID flatId) {
        this.flatId = flatId;
    }

    public Short getUnits() {
        return units;
    }

    public void setUnits(Short units) {
        this.units = units;
    }
}
