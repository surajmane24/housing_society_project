package com.hsp.flat.entity;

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
import org.hibernate.annotations.SQLRestriction;

/** A flat, shop or office in a wing (F-003 US-4). The label shown everywhere is {@code <wing code>-<number>}, computed on reading (AC-3.3). */
@Entity
@Table(name = "flat")
@SQLRestriction("deleted_at IS NULL")
public class Flat extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "wing_id", nullable = false)
    private Wing wing;

    @Column(name = "number", nullable = false, length = 10)
    private String number;

    /** Made by the database from the label: its natural order (V42, B-043). */
    @Column(name = "number_sort", insertable = false, updatable = false)
    private String numberSort;

    @Column(name = "floor", nullable = false)
    private short floor;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20)
    private FlatType type;

    @Enumerated(EnumType.STRING)
    @Column(name = "use", nullable = false, length = 20)
    private FlatUse use;

    /** Square feet, never a floating-point type (BR-3). */
    @Column(name = "area", nullable = false, precision = 7, scale = 2)
    private BigDecimal area;

    @Column(name = "share_certificate_no", length = 30)
    private String shareCertificateNo;

    @Column(name = "owner_lives_here", nullable = false)
    private boolean ownerLivesHere = true;

    protected Flat() {}

    public Flat(Wing wing, String number, short floor, FlatType type, FlatUse use, BigDecimal area, String shareCertificateNo,
            boolean ownerLivesHere) {
        this.wing = wing;
        this.number = number;
        this.floor = floor;
        this.type = type;
        this.use = use;
        this.area = area.setScale(2, java.math.RoundingMode.UNNECESSARY);
        this.shareCertificateNo = shareCertificateNo;
        this.ownerLivesHere = ownerLivesHere;
    }

    public Wing getWing() {
        return wing;
    }

    public String getNumber() {
        return number;
    }

    public short getFloor() {
        return floor;
    }

    public FlatType getType() {
        return type;
    }

    public FlatUse getUse() {
        return use;
    }

    public BigDecimal getArea() {
        return area;
    }

    public String getShareCertificateNo() {
        return shareCertificateNo;
    }

    public boolean isOwnerLivesHere() {
        return ownerLivesHere;
    }

    /** {@code A-302}: the code of the wing, a dash and the number. */
    public String getLabel() {
        return wing.getCode() + "-" + number;
    }

    public void change(Wing wing, String number, short floor, FlatType type, FlatUse use, BigDecimal area, String shareCertificateNo,
            boolean ownerLivesHere) {
        this.wing = wing;
        this.number = number;
        this.floor = floor;
        this.type = type;
        this.use = use;
        this.area = area.setScale(2, java.math.RoundingMode.UNNECESSARY);
        this.shareCertificateNo = shareCertificateNo;
        this.ownerLivesHere = ownerLivesHere;
    }
}
