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

/**
 * One thing a flat owes: its opening dues or one bill (ADR-015). Written only by {@code DuesLedger}. The paid, waived and
 * outstanding amounts change together ({@link #recompute()}), because the database checks that they add up (trap 7).
 */
@Entity
@Table(name = "flat_due")
@SQLRestriction("deleted_at IS NULL")
public class FlatDue extends BaseEntity {

    @Column(name = "flat_id", nullable = false, updatable = false)
    private UUID flatId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 10, updatable = false)
    private DueKind kind;

    @Column(name = "opening_balance_id", updatable = false)
    private UUID openingBalanceId;

    @Column(name = "bill_id", updatable = false)
    private UUID billId;

    @Column(name = "bill_number", length = 20, updatable = false)
    private String billNumber;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Column(name = "charges", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal charges;

    @Column(name = "late_fee", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal lateFee = BigDecimal.ZERO;

    @Column(name = "late_fee_waived", nullable = false, precision = 12, scale = 2)
    private BigDecimal lateFeeWaived = BigDecimal.ZERO;

    @Column(name = "charges_paid", nullable = false, precision = 12, scale = 2)
    private BigDecimal chargesPaid = BigDecimal.ZERO;

    @Column(name = "late_fee_paid", nullable = false, precision = 12, scale = 2)
    private BigDecimal lateFeePaid = BigDecimal.ZERO;

    @Column(name = "outstanding", nullable = false, precision = 12, scale = 2)
    private BigDecimal outstanding;

    @Column(name = "voided_at")
    private Instant voidedAt;

    public FlatDue() {}

    public static FlatDue forBill(UUID flatId, UUID billId, String billNumber, LocalDate dueDate, BigDecimal charges, BigDecimal lateFee) {
        FlatDue d = new FlatDue();
        d.flatId = flatId;
        d.kind = DueKind.BILL;
        d.billId = billId;
        d.billNumber = billNumber;
        d.dueDate = dueDate;
        d.charges = charges;
        d.lateFee = lateFee;
        d.recompute();
        return d;
    }

    public static FlatDue forOpening(UUID flatId, UUID openingBalanceId, LocalDate asOn, BigDecimal amount) {
        FlatDue d = new FlatDue();
        d.flatId = flatId;
        d.kind = DueKind.OPENING;
        d.openingBalanceId = openingBalanceId;
        d.dueDate = asOn;
        d.charges = amount;
        d.recompute();
        return d;
    }

    /** Charges still to pay, before the late fee. */
    public BigDecimal chargesOpen() {
        return charges.subtract(chargesPaid);
    }

    /** Late fee still to pay: not waived, not paid. */
    public BigDecimal lateFeeOpen() {
        return lateFee.subtract(lateFeeWaived).subtract(lateFeePaid);
    }

    public final void recompute() {
        outstanding = charges.add(lateFee).subtract(lateFeeWaived).subtract(chargesPaid).subtract(lateFeePaid);
    }

    public void addPaid(AllocationPart part, BigDecimal amount) {
        if (part == AllocationPart.CHARGES) {
            chargesPaid = chargesPaid.add(amount);
        } else {
            lateFeePaid = lateFeePaid.add(amount);
        }
        recompute();
    }

    public void removePaid(AllocationPart part, BigDecimal amount) {
        addPaid(part, amount.negate());
    }

    public void waiveLateFee() {
        lateFeeWaived = lateFee;
        recompute();
    }

    public void voidIt(Instant at) {
        voidedAt = at;
    }

    public boolean isOpen() {
        return voidedAt == null && outstanding.signum() > 0;
    }

    public UUID getFlatId() {
        return flatId;
    }

    public DueKind getKind() {
        return kind;
    }

    public UUID getOpeningBalanceId() {
        return openingBalanceId;
    }

    public UUID getBillId() {
        return billId;
    }

    public String getBillNumber() {
        return billNumber;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public void setDueDate(LocalDate dueDate) {
        this.dueDate = dueDate;
    }

    public BigDecimal getCharges() {
        return charges;
    }

    public BigDecimal getLateFee() {
        return lateFee;
    }

    public BigDecimal getLateFeeWaived() {
        return lateFeeWaived;
    }

    public BigDecimal getChargesPaid() {
        return chargesPaid;
    }

    public BigDecimal getLateFeePaid() {
        return lateFeePaid;
    }

    public BigDecimal getOutstanding() {
        return outstanding;
    }

    public Instant getVoidedAt() {
        return voidedAt;
    }
}
