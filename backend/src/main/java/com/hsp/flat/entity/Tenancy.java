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
import java.time.LocalDate;
import org.hibernate.annotations.SQLRestriction;

/** One stay of one tenant household in a flat (BR-4: at most one current tenancy per flat). Written only by {@code LinkCommandService}. */
@Entity
@Table(name = "tenancy")
@SQLRestriction("deleted_at IS NULL")
public class Tenancy extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "flat_id", nullable = false, updatable = false)
    private Flat flat;

    @Column(name = "moved_in_on", nullable = false)
    private LocalDate movedInOn;

    @Column(name = "moved_out_on")
    private LocalDate movedOutOn;

    @Column(name = "agreement_start")
    private LocalDate agreementStart;

    @Column(name = "agreement_end")
    private LocalDate agreementEnd;

    @Enumerated(EnumType.STRING)
    @Column(name = "police_verification", nullable = false, length = 20)
    private PoliceVerification policeVerification = PoliceVerification.NOT_RECORDED;

    @Column(name = "police_verified_on")
    private LocalDate policeVerifiedOn;

    protected Tenancy() {}

    public Tenancy(Flat flat, LocalDate movedInOn) {
        this.flat = flat;
        this.movedInOn = movedInOn;
    }

    public Flat getFlat() {
        return flat;
    }

    public LocalDate getMovedInOn() {
        return movedInOn;
    }

    public void setMovedInOn(LocalDate movedInOn) {
        this.movedInOn = movedInOn;
    }

    public LocalDate getMovedOutOn() {
        return movedOutOn;
    }

    public void setMovedOutOn(LocalDate movedOutOn) {
        this.movedOutOn = movedOutOn;
    }

    public LocalDate getAgreementStart() {
        return agreementStart;
    }

    public LocalDate getAgreementEnd() {
        return agreementEnd;
    }

    public PoliceVerification getPoliceVerification() {
        return policeVerification;
    }

    public LocalDate getPoliceVerifiedOn() {
        return policeVerifiedOn;
    }

    public boolean isCurrent() {
        return movedOutOn == null;
    }

    public void setAgreement(LocalDate start, LocalDate end, PoliceVerification verification, LocalDate verifiedOn) {
        this.agreementStart = start;
        this.agreementEnd = end;
        this.policeVerification = verification;
        this.policeVerifiedOn = verifiedOn;
    }
}
