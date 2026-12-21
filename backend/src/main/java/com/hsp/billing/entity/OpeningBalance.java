package com.hsp.billing.entity;

import com.hsp.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import org.hibernate.annotations.SQLRestriction;

/** What a flat owed or had paid in advance on the "As on" date. It is not a bill and not a payment (BR-15); a change replaces the row. */
@Entity
@Table(name = "opening_balance")
@SQLRestriction("deleted_at IS NULL")
public class OpeningBalance extends BaseEntity {

    @Column(name = "flat_id", nullable = false, updatable = false)
    private UUID flatId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 10, updatable = false)
    private OpeningKind kind;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal amount;

    public OpeningBalance() {}

    public OpeningBalance(UUID flatId, OpeningKind kind, BigDecimal amount) {
        this.flatId = flatId;
        this.kind = kind;
        this.amount = amount;
    }

    public UUID getFlatId() {
        return flatId;
    }

    public OpeningKind getKind() {
        return kind;
    }

    public BigDecimal getAmount() {
        return amount;
    }
}
