package com.hsp.billing.entity;

import com.hsp.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import org.hibernate.annotations.SQLRestriction;

/**
 * One line of a bill. Copies head name, method, rate and quantity (design 4.5). The composite foreign key
 * {@code (bill_id, society_id)} is enforced by the database; {@code society_id} is filled by the tenant id as for every entity.
 */
@Entity
@Table(name = "bill_line")
@SQLRestriction("deleted_at IS NULL")
public class BillLine extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bill_id", nullable = false, updatable = false)
    private Bill bill;

    @Column(name = "line_no", nullable = false, updatable = false)
    private short lineNo;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 20, updatable = false)
    private BillLineSource source = BillLineSource.CHARGE_HEAD;

    @Column(name = "charge_head_id", updatable = false)
    private UUID chargeHeadId;

    @Column(name = "head_name", nullable = false, length = 60, updatable = false)
    private String headName;

    @Enumerated(EnumType.STRING)
    @Column(name = "method", nullable = false, length = 20, updatable = false)
    private ChargeMethod method;

    @Column(name = "rate", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal rate;

    @Column(name = "quantity", nullable = false, precision = 9, scale = 2, updatable = false)
    private BigDecimal quantity;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal amount;

    public BillLine() {}

    public Bill getBill() { return bill; }
    public void setBill(Bill v) { this.bill = v; }
    public short getLineNo() { return lineNo; }
    public void setLineNo(short v) { this.lineNo = v; }
    public BillLineSource getSource() { return source; }
    public void setSource(BillLineSource v) { this.source = v; }
    public UUID getChargeHeadId() { return chargeHeadId; }
    public void setChargeHeadId(UUID v) { this.chargeHeadId = v; }
    public String getHeadName() { return headName; }
    public void setHeadName(String v) { this.headName = v; }
    public ChargeMethod getMethod() { return method; }
    public void setMethod(ChargeMethod v) { this.method = v; }
    public BigDecimal getRate() { return rate; }
    public void setRate(BigDecimal v) { this.rate = v; }
    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal v) { this.quantity = v; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal v) { this.amount = v; }
}
