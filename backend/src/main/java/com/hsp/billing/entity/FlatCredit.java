package com.hsp.billing.entity;

import com.hsp.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.SQLRestriction;

/** One source of money of a flat: its opening advance or one payment (ADR-015). Written only by {@code DuesLedger}. */
@Entity
@Table(name = "flat_credit")
@SQLRestriction("deleted_at IS NULL")
public class FlatCredit extends BaseEntity {

    @Column(name = "flat_id", nullable = false, updatable = false)
    private UUID flatId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 10, updatable = false)
    private CreditKind kind;

    @Column(name = "opening_balance_id", updatable = false)
    private UUID openingBalanceId;

    @Column(name = "payment_id", updatable = false)
    private UUID paymentId;

    @Column(name = "receipt_number", length = 20, updatable = false)
    private String receiptNumber;

    @Column(name = "received_on", nullable = false)
    private LocalDate receivedOn;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal amount;

    @Column(name = "used", nullable = false, precision = 12, scale = 2)
    private BigDecimal used = BigDecimal.ZERO;

    @Column(name = "remaining", nullable = false, precision = 12, scale = 2)
    private BigDecimal remaining;

    @Column(name = "voided_at")
    private Instant voidedAt;

    public FlatCredit() {}

    public static FlatCredit forPayment(UUID flatId, UUID paymentId, String receiptNumber, LocalDate receivedOn, BigDecimal amount) {
        FlatCredit c = new FlatCredit();
        c.flatId = flatId;
        c.kind = CreditKind.PAYMENT;
        c.paymentId = paymentId;
        c.receiptNumber = receiptNumber;
        c.receivedOn = receivedOn;
        c.amount = amount;
        c.remaining = amount;
        return c;
    }

    public static FlatCredit forOpening(UUID flatId, UUID openingBalanceId, LocalDate asOn, BigDecimal amount) {
        FlatCredit c = new FlatCredit();
        c.flatId = flatId;
        c.kind = CreditKind.OPENING;
        c.openingBalanceId = openingBalanceId;
        c.receivedOn = asOn;
        c.amount = amount;
        c.remaining = amount;
        return c;
    }

    public void addUsed(BigDecimal delta) {
        used = used.add(delta);
        remaining = amount.subtract(used);
    }

    public void voidIt(Instant at) {
        voidedAt = at;
    }

    public boolean isOpen() {
        return voidedAt == null && remaining.signum() > 0;
    }

    public UUID getFlatId() {
        return flatId;
    }

    public CreditKind getKind() {
        return kind;
    }

    public UUID getOpeningBalanceId() {
        return openingBalanceId;
    }

    public UUID getPaymentId() {
        return paymentId;
    }

    public String getReceiptNumber() {
        return receiptNumber;
    }

    public LocalDate getReceivedOn() {
        return receivedOn;
    }

    public void setReceivedOn(LocalDate receivedOn) {
        this.receivedOn = receivedOn;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public BigDecimal getUsed() {
        return used;
    }

    public BigDecimal getRemaining() {
        return remaining;
    }

    public Instant getVoidedAt() {
        return voidedAt;
    }
}
