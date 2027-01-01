package com.hsp.statement.entity;

import com.hsp.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.type.SqlTypes;

/** The share of one flat in a line, and its payment once it is recorded. A line without a split has one part (D-5, D-6). */
@Entity
@Table(name = "statement_line_part")
@SQLRestriction("deleted_at IS NULL")
public class StatementLinePart extends BaseEntity {

    @Column(name = "line_id", nullable = false, updatable = false)
    private UUID lineId;

    @JdbcTypeCode(SqlTypes.SMALLINT)
    @Column(name = "part_no", nullable = false, updatable = false)
    private int partNo;

    @Column(name = "flat_id", nullable = false, updatable = false)
    private UUID flatId;

    @Column(name = "amount", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(name = "request_key", nullable = false, updatable = false)
    private UUID requestKey;

    @Column(name = "payment_id")
    private UUID paymentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private PartStatus status;

    protected StatementLinePart() {}

    /** A planned part with a new key; the key is the {@code Idempotency-Key} of its payment, so one part never gives two payments. */
    public StatementLinePart(UUID lineId, int partNo, UUID flatId, BigDecimal amount) {
        this.lineId = lineId;
        this.partNo = partNo;
        this.flatId = flatId;
        this.amount = amount;
        this.requestKey = UUID.randomUUID();
        this.status = PartStatus.PLANNED;
    }

    public void recorded(UUID payment) {
        this.paymentId = payment;
        this.status = PartStatus.RECORDED;
    }

    /** @param byMistake the part is open again and gets a new part for its new payment; else the money never came and it stays done (AC-9.2) */
    public void reversed(boolean byMistake) {
        this.status = byMistake ? PartStatus.REVERSED_MISTAKE : PartStatus.REVERSED_FAILED;
    }

    public UUID getLineId() {
        return lineId;
    }

    public int getPartNo() {
        return partNo;
    }

    public UUID getFlatId() {
        return flatId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public UUID getRequestKey() {
        return requestKey;
    }

    public UUID getPaymentId() {
        return paymentId;
    }

    public PartStatus getStatus() {
        return status;
    }
}
