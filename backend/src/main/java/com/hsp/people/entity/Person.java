package com.hsp.people.entity;

import com.hsp.common.contact.MobileNumber;
import com.hsp.common.entity.AuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/**
 * One human being = one mobile number (BR-4). Platform-level: not scoped by society, because the number is unique
 * over all societies. Use {@code PersonRepository} only inside {@code com.hsp.people.service} (build rule).
 */
@Entity
@Table(name = "person")
@SQLRestriction("deleted_at IS NULL")
public class Person extends AuditedEntity {

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    /** E.164, {@code +919876543210}. Never log it: use {@link #getMobile()}, whose toString is masked. */
    @Column(name = "mobile", nullable = false, length = 16)
    private String mobile;

    @Column(name = "email", length = 254)
    private String email;

    @Column(name = "language", nullable = false, length = 5)
    private String language = "en";

    /** F-010 (V18, D-17): when the e-mail address was confirmed; null = not confirmed. Read-only until slice B writes it (T-B2). */
    @Column(name = "email_confirmed_at", insertable = false, updatable = false)
    private java.time.Instant emailConfirmedAt;

    protected Person() {}

    public Person(String name, MobileNumber mobile) {
        this.name = name;
        this.mobile = mobile.e164();
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public MobileNumber getMobile() {
        return MobileNumber.of(mobile);
    }

    public void setMobile(MobileNumber mobile) {
        this.mobile = mobile.e164();
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getLanguage() {
        return language;
    }

    public void setLanguage(String language) {
        this.language = language;
    }

    public java.time.Instant getEmailConfirmedAt() {
        return emailConfirmedAt;
    }
}
