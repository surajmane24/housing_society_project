package com.hsp.billing.entity;

import com.hsp.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.hibernate.annotations.SQLRestriction;

/** Billing settings of the society, at most one row (design 4.5). Months are the first day of the month. */
@Entity
@Table(name = "billing_settings")
@SQLRestriction("deleted_at IS NULL")
public class BillingSettings extends BaseEntity {

    @Column(name = "auto_billing", nullable = false)
    private boolean autoBilling;

    @Column(name = "first_billing_month")
    private java.time.LocalDate firstBillingMonth;

    @Column(name = "bill_day", nullable = false)
    private short billDay;

    @Column(name = "due_days", nullable = false)
    private short dueDays;

    @Column(name = "bill_note", length = 500)
    private String billNote;

    @Enumerated(EnumType.STRING)
    @Column(name = "late_fee_method", nullable = false, length = 20)
    private LateFeeMethod lateFeeMethod = LateFeeMethod.OFF;

    @Column(name = "late_fee_rate", precision = 4, scale = 2)
    private BigDecimal lateFeeRate;

    @Column(name = "late_fee_amount", precision = 12, scale = 2)
    private BigDecimal lateFeeAmount;

    @Column(name = "late_fee_grace_days")
    private Short lateFeeGraceDays;

    public BillingSettings() {}

    public boolean isAutoBilling() {
        return autoBilling;
    }

    public void setAutoBilling(boolean autoBilling) {
        this.autoBilling = autoBilling;
    }

    public java.time.LocalDate getFirstBillingMonth() {
        return firstBillingMonth;
    }

    public void setFirstBillingMonth(java.time.LocalDate firstBillingMonth) {
        this.firstBillingMonth = firstBillingMonth;
    }

    public short getBillDay() {
        return billDay;
    }

    public void setBillDay(short billDay) {
        this.billDay = billDay;
    }

    public short getDueDays() {
        return dueDays;
    }

    public void setDueDays(short dueDays) {
        this.dueDays = dueDays;
    }

    public String getBillNote() {
        return billNote;
    }

    public void setBillNote(String billNote) {
        this.billNote = billNote;
    }

    public LateFeeMethod getLateFeeMethod() {
        return lateFeeMethod;
    }

    public BigDecimal getLateFeeRate() {
        return lateFeeRate;
    }

    public BigDecimal getLateFeeAmount() {
        return lateFeeAmount;
    }

    public Short getLateFeeGraceDays() {
        return lateFeeGraceDays;
    }

    public void setLateFee(LateFeeMethod method, BigDecimal rate, BigDecimal amount, Short graceDays) {
        this.lateFeeMethod = method;
        this.lateFeeRate = rate;
        this.lateFeeAmount = amount;
        this.lateFeeGraceDays = graceDays;
    }
}
