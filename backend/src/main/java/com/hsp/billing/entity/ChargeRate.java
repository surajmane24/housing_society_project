package com.hsp.billing.entity;

import com.hsp.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** A rate of a charge head from a month on (day 1). The head is a plain column, no relation (design 4.5). */
@Entity
@Table(name = "charge_rate")
@SQLRestriction("deleted_at IS NULL")
public class ChargeRate extends BaseEntity {

    @Column(name = "charge_head_id", nullable = false, updatable = false)
    private java.util.UUID chargeHeadId;

    @Column(name = "effective_from", nullable = false)
    private java.time.LocalDate effectiveFrom;

    @Column(name = "residential_rate")
    private java.math.BigDecimal residentialRate;

    @Column(name = "commercial_rate")
    private java.math.BigDecimal commercialRate;

    @Column(name = "unit_rate")
    private java.math.BigDecimal unitRate;

    public ChargeRate() {}

    public java.util.UUID getChargeHeadId() {
        return chargeHeadId;
    }

    public void setChargeHeadId(java.util.UUID chargeHeadId) {
        this.chargeHeadId = chargeHeadId;
    }

    public java.time.LocalDate getEffectiveFrom() {
        return effectiveFrom;
    }

    public void setEffectiveFrom(java.time.LocalDate effectiveFrom) {
        this.effectiveFrom = effectiveFrom;
    }

    public java.math.BigDecimal getResidentialRate() {
        return residentialRate;
    }

    public void setResidentialRate(java.math.BigDecimal residentialRate) {
        this.residentialRate = residentialRate;
    }

    public java.math.BigDecimal getCommercialRate() {
        return commercialRate;
    }

    public void setCommercialRate(java.math.BigDecimal commercialRate) {
        this.commercialRate = commercialRate;
    }

    public java.math.BigDecimal getUnitRate() {
        return unitRate;
    }

    public void setUnitRate(java.math.BigDecimal unitRate) {
        this.unitRate = unitRate;
    }
}
