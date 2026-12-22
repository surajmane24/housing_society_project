package com.hsp.notification.entity;

import com.hsp.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.type.SqlTypes;

/** An e-mail confirmation code (US-6): the code and the address only as keyed MACs (D-17). Used in slice B. */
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

    protected EmailConfirmation() {}

    public EmailConfirmation(UUID memberId, UUID personId, String addressHash, String codeHash, Instant validUntil) {
        this.memberId = memberId;
        this.personId = personId;
        this.addressHash = addressHash;
        this.codeHash = codeHash;
        this.validUntil = validUntil;
    }

    public UUID getMemberId() {
        return memberId;
    }

    public UUID getPersonId() {
        return personId;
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
