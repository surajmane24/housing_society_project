package com.hsp.notification.entity;

import com.hsp.common.entity.BaseEntity;
import com.hsp.notification.api.AddressProofs.Purpose;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.type.SqlTypes;

/**
 * A code mailed to an address to prove that the person can read it: the confirmation of F-010 (US-6) and the two steps of an address change (F-025
 * US-8). The code and the address only as keyed MACs (D-17). A row of a change also names its session and the address of that moment.
 */
@Entity
@Table(name = "email_confirmation")
@SQLRestriction("deleted_at IS NULL")
public class EmailConfirmation extends BaseEntity {

    @Column(name = "member_id", nullable = false, updatable = false)
    private UUID memberId;

    @Column(name = "person_id", nullable = false, updatable = false)
    private UUID personId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "address_hash", length = 64, nullable = false, updatable = false)
    private String addressHash;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "code_hash", length = 64, nullable = false)
    private String codeHash;

    @Column(name = "valid_until", nullable = false, updatable = false)
    private Instant validUntil;

    @Column(name = "wrong_tries", nullable = false)
    private short wrongTries;

    @Column(name = "used_at")
    private Instant usedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "purpose", length = 16, nullable = false, updatable = false)
    private Purpose purpose;

    @Column(name = "session_id", updatable = false)
    private UUID sessionId;

    @Column(name = "proved_at")
    private Instant provedAt;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "base_hash", length = 64, updatable = false)
    private String baseHash;

    protected EmailConfirmation() {}

    public EmailConfirmation(UUID memberId, UUID personId, Purpose purpose, UUID sessionId, String addressHash, String baseHash, String codeHash,
            Instant validUntil) {
        this.memberId = memberId;
        this.personId = personId;
        this.purpose = purpose;
        this.sessionId = sessionId;
        this.addressHash = addressHash;
        this.baseHash = baseHash;
        this.codeHash = codeHash;
        this.validUntil = validUntil;
    }

    public UUID getMemberId() {
        return memberId;
    }

    public UUID getPersonId() {
        return personId;
    }

    public Purpose getPurpose() {
        return purpose;
    }

    /** The session that asked; null for a confirmation. */
    public UUID getSessionId() {
        return sessionId;
    }

    /** When step 1 of a change succeeded; null before, and for the other purposes. */
    public Instant getProvedAt() {
        return provedAt;
    }

    public void markProved(Instant at) {
        this.provedAt = at;
    }

    /** The hash of the address the person had when he asked; null for a confirmation. */
    public String getBaseHash() {
        return baseHash;
    }

    public String getAddressHash() {
        return addressHash;
    }

    public String getCodeHash() {
        return codeHash;
    }

    public void setCodeHash(String codeHash) {
        this.codeHash = codeHash;
    }

    public Instant getValidUntil() {
        return validUntil;
    }

    public short getWrongTries() {
        return wrongTries;
    }

    public void addWrongTry() {
        this.wrongTries++;
    }

    public Instant getUsedAt() {
        return usedAt;
    }

    public void markUsed(Instant at) {
        this.usedAt = at;
    }
}
