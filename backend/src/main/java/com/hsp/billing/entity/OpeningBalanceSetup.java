package com.hsp.billing.entity;

import com.hsp.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;
import org.hibernate.annotations.SQLRestriction;

/** The one "As on" date of a society's opening balances (BR-15, F-005 US-8). */
@Entity
@Table(name = "opening_balance_setup")
@SQLRestriction("deleted_at IS NULL")
public class OpeningBalanceSetup extends BaseEntity {

    @Column(name = "as_on", nullable = false)
    private LocalDate asOn;

    public OpeningBalanceSetup() {}

    public LocalDate getAsOn() {
        return asOn;
    }

    public void setAsOn(LocalDate asOn) {
        this.asOn = asOn;
    }
}
