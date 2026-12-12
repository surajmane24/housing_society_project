package com.hsp.society.entity;

import com.hsp.common.entity.AuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalDate;
import org.hibernate.annotations.SQLRestriction;

/** A housing society with its official data (F-003 US-2). Platform-level (no {@code society_id}). */
@Entity
@Table(name = "society")
@SQLRestriction("deleted_at IS NULL")
public class Society extends AuditedEntity {

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "registration_no", length = 50)
    private String registrationNo;

    @Column(name = "registration_date")
    private LocalDate registrationDate;

    @Column(name = "address_line1", length = 150)
    private String addressLine1;

    @Column(name = "address_line2", length = 150)
    private String addressLine2;

    @Column(name = "locality", length = 150)
    private String locality;

    @Column(name = "city", length = 80)
    private String city;

    @Column(name = "state_code", length = 2)
    private String stateCode;

    @Column(name = "pin_code", length = 6)
    private String pinCode;

    @Column(name = "email", length = 254)
    private String email;

    @Column(name = "phone", length = 16)
    private String phone;

    @Column(name = "pan", length = 10)
    private String pan;

    @Column(name = "gstin", length = 15)
    private String gstin;

    @Enumerated(EnumType.STRING)
    @Column(name = "area_basis", nullable = false, length = 20)
    private AreaBasis areaBasis = AreaBasis.CARPET;

    protected Society() {}

    public Society(String name) {
        this.name = name;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getRegistrationNo() {
        return registrationNo;
    }

    public LocalDate getRegistrationDate() {
        return registrationDate;
    }

    public String getAddressLine1() {
        return addressLine1;
    }

    public String getAddressLine2() {
        return addressLine2;
    }

    public String getLocality() {
        return locality;
    }

    public String getCity() {
        return city;
    }

    public String getStateCode() {
        return stateCode;
    }

    public String getPinCode() {
        return pinCode;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public String getPan() {
        return pan;
    }

    public String getGstin() {
        return gstin;
    }

    public AreaBasis getAreaBasis() {
        return areaBasis;
    }

    /** The profile of US-2 is complete when address line 1, city, state and PIN code are set (AC-2.1). */
    public boolean isProfileComplete() {
        return addressLine1 != null && city != null && stateCode != null && pinCode != null;
    }

    /** Sets the fields of the profile form. Values are already checked and cleaned by {@code SocietyProfileService}. */
    public void applyProfile(String name, String registrationNo, LocalDate registrationDate, String addressLine1, String addressLine2,
            String locality, String city, String stateCode, String pinCode, String email, String phone, String pan, String gstin,
            AreaBasis areaBasis) {
        this.name = name;
        this.registrationNo = registrationNo;
        this.registrationDate = registrationDate;
        this.addressLine1 = addressLine1;
        this.addressLine2 = addressLine2;
        this.locality = locality;
        this.city = city;
        this.stateCode = stateCode;
        this.pinCode = pinCode;
        this.email = email;
        this.phone = phone;
        this.pan = pan;
        this.gstin = gstin;
        this.areaBasis = areaBasis;
    }
}
