package com.hsp.testrecord.entity;

import com.hsp.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import org.hibernate.annotations.SQLRestriction;

/** Test classpath only: shows how every later entity is written (BaseEntity + soft-delete restriction). */
@Entity
@Table(name = "test_record")
@SQLRestriction("deleted_at IS NULL")
public class TestRecord extends BaseEntity {

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    protected TestRecord() {}

    public TestRecord(String name, BigDecimal amount) {
        this.name = name;
        setAmount(amount);
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        // numeric(12,2): keep the in-memory value identical to what the database returns
        this.amount = amount.setScale(2, java.math.RoundingMode.UNNECESSARY);
    }
}
