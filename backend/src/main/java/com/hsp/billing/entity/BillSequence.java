package com.hsp.billing.entity;

import com.hsp.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** Last number used in a series (bill or receipt) in a financial year (gapless numbers, BR-12, BR-11). */
@Entity
@Table(name = "bill_sequence")
@SQLRestriction("deleted_at IS NULL")
public class BillSequence extends BaseEntity {

    @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
    @Column(name = "series", length = 10, nullable = false, updatable = false)
    private SeriesKind series = SeriesKind.BILL;

    @Column(name = "financial_year", length = 7, nullable = false)
    private String financialYear;

    @Column(name = "last_number", nullable = false)
    private int lastNumber;

    public BillSequence() {}

    public SeriesKind getSeries() {
        return series;
    }

    public void setSeries(SeriesKind series) {
        this.series = series;
    }

    public String getFinancialYear() {
        return financialYear;
    }

    public void setFinancialYear(String financialYear) {
        this.financialYear = financialYear;
    }

    public int getLastNumber() {
        return lastNumber;
    }

    public void setLastNumber(int lastNumber) {
        this.lastNumber = lastNumber;
    }
}
