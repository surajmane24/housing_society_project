package com.hsp.statement.entity;

import com.hsp.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.type.SqlTypes;

/** "This payer pays for this flat" (US-8). The key is a keyed hash; whether the sign is sure is decided by {@code RememberedPayers} (D-10). */
@Entity
@Table(name = "remembered_payer")
@SQLRestriction("deleted_at IS NULL")
public class RememberedPayer extends BaseEntity {

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, updatable = false, length = 10)
    private PayerKind kind;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "payer_key", nullable = false, length = 64)
    private String payerKey;

    @Column(name = "payer_text", length = 100)
    private String payerText;

    @Column(name = "flat_id", nullable = false, updatable = false)
    private UUID flatId;

    @Column(name = "last_used_on", nullable = false)
    private LocalDate lastUsedOn;

    @Column(name = "uses", nullable = false)
    private int uses;

    protected RememberedPayer() {}

    public RememberedPayer(PayerKind kind, String payerKey, String payerText, UUID flatId, LocalDate usedOn) {
        this.kind = kind;
        this.payerKey = payerKey;
        this.payerText = payerText;
        this.flatId = flatId;
        this.lastUsedOn = usedOn;
        this.uses = 1;
    }

    public void usedAgain(LocalDate on) {
        this.lastUsedOn = on.isAfter(lastUsedOn) ? on : lastUsedOn;
        this.uses++;
    }

    /** Call it right before the soft delete: the database takes no forgotten payer with a text. The random key finds nobody again. */
    public void forget() {
        this.payerText = null;
        this.payerKey = (UUID.randomUUID().toString() + UUID.randomUUID()).replace("-", "");
    }

    public PayerKind getKind() {
        return kind;
    }

    public String getPayerKey() {
        return payerKey;
    }

    public String getPayerText() {
        return payerText;
    }

    public UUID getFlatId() {
        return flatId;
    }

    public LocalDate getLastUsedOn() {
        return lastUsedOn;
    }

    public int getUses() {
        return uses;
    }
}
