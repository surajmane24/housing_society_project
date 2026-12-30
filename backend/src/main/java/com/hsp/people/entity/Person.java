package com.hsp.people.entity;

import com.hsp.common.contact.EmailAddress;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.entity.AuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.Objects;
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

    /**
     * F-010 (V18, D-17): when the e-mail address was confirmed by the code; null = not confirmed. Cleared by {@link #setEmail} when the address
     * changes (AC-6.5) and set only by {@link #confirmEmail}. The database refuses a confirmed time without an address.
     */
    @Column(name = "email_confirmed_at", insertable = false)
    private java.time.Instant emailConfirmedAt;

    /**
     * F-025 (V31, D-5): true only for a person from before F-025 who has no address. The database refuses every other person without one. No code
     * sets it to true: it is not part of an insert, and there is no setter. The first address ends it.
     */
    @Column(name = "email_exempt", nullable = false, insertable = false)
    private boolean emailExempt;

    protected Person() {}

    /** Every new person has an address, because his login codes go there (BR-2). */
    public Person(String name, MobileNumber mobile, EmailAddress email) {
        this.name = name;
        this.mobile = mobile.e164();
        setEmail(email);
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

    /**
     * A different address (ignoring case and surrounding spaces) is not confirmed any more (AC-6.5); the same address keeps its state. An address
     * is only replaced, never removed (BR-10). Outside the creation of a person only {@code com.hsp.people.service} calls this.
     */
    public void setEmail(EmailAddress email) {
        Objects.requireNonNull(email, "An e-mail address cannot be removed");
        if (!email.normalised().equals(EmailAddress.normalise(this.email))) {
            this.emailConfirmedAt = null;
        }
        this.email = email.value();
        this.emailExempt = false;
    }

    /** The person typed the right code for the current address (US-6). Refused when there is no address. */
    public void confirmEmail(java.time.Instant at) {
        if (email == null || email.isBlank()) {
            throw new IllegalStateException("There is no e-mail address to confirm");
        }
        this.emailConfirmedAt = at;
    }

    public String getLanguage() {
        return language;
    }

    public boolean isEmailExempt() {
        return emailExempt;
    }

    public void setLanguage(String language) {
        this.language = language;
    }

    public java.time.Instant getEmailConfirmedAt() {
        return emailConfirmedAt;
    }
}
