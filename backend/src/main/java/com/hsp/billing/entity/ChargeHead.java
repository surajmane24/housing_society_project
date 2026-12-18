package com.hsp.billing.entity;

import com.hsp.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** A charge head: maintenance, sinking fund, parking... (design 4.5). */
@Entity
@Table(name = "charge_head")
@SQLRestriction("deleted_at IS NULL")
public class ChargeHead extends BaseEntity {

    @Column(name = "name", length = 60, nullable = false)
    private String name;

    @Column(name = "description", length = 200)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "method", length = 20, nullable = false)
    private ChargeMethod method;

    @Enumerated(EnumType.STRING)
    @Column(name = "applies_to", length = 20, nullable = false)
    private AppliesTo appliesTo;

    @Column(name = "display_order", nullable = false)
    private short displayOrder;

    @Column(name = "active", nullable = false)
    private boolean active;

    public ChargeHead() {}

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public ChargeMethod getMethod() {
        return method;
    }

    public void setMethod(ChargeMethod method) {
        this.method = method;
    }

    public AppliesTo getAppliesTo() {
        return appliesTo;
    }

    public void setAppliesTo(AppliesTo appliesTo) {
        this.appliesTo = appliesTo;
    }

    public short getDisplayOrder() {
        return displayOrder;
    }

    public void setDisplayOrder(short displayOrder) {
        this.displayOrder = displayOrder;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }
}
