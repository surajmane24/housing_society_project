package com.hsp.billing.entity;

import com.hsp.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.SQLRestriction;

/**
 * One row of the breakdown of a "Late fee" line: which late bill, how many days up to which day, and how much (F-005 AC-11.1). Written
 * only by {@code ChargeService.issue} and never changed. {@code billId} is the bill that HOLDS the late fee, {@code lateBillId} the late one.
 */
@Entity
@Table(name = "bill_late_fee")
@SQLRestriction("deleted_at IS NULL")
public class BillLateFee extends BaseEntity {

    @Column(name = "bill_id", nullable = false, updatable = false)
    private UUID billId;

    @Column(name = "late_bill_id", nullable = false, updatable = false)
    private UUID lateBillId;

    @Column(name = "late_bill_number", nullable = false, length = 20, updatable = false)
    private String lateBillNumber;

    @Column(name = "days", nullable = false, updatable = false)
    private int days;

    @Column(name = "counted_to", nullable = false, updatable = false)
    private LocalDate countedTo;

    @Column(name = "due_so_far", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal dueSoFar;

    @Column(name = "already_charged", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal alreadyCharged;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal amount;

    public BillLateFee() {}

    public BillLateFee(UUID billId, UUID lateBillId, String lateBillNumber, int days, LocalDate countedTo, BigDecimal dueSoFar, BigDecimal alreadyCharged, BigDecimal amount) {
        this.billId = billId;
        this.lateBillId = lateBillId;
        this.lateBillNumber = lateBillNumber;
        this.days = days;
        this.countedTo = countedTo;
        this.dueSoFar = dueSoFar;
        this.alreadyCharged = alreadyCharged;
        this.amount = amount;
    }

    public UUID getBillId() { return billId; }
    public UUID getLateBillId() { return lateBillId; }
    public String getLateBillNumber() { return lateBillNumber; }
    public int getDays() { return days; }
    public LocalDate getCountedTo() { return countedTo; }
    public BigDecimal getDueSoFar() { return dueSoFar; }
    public BigDecimal getAlreadyCharged() { return alreadyCharged; }
    public BigDecimal getAmount() { return amount; }
}
