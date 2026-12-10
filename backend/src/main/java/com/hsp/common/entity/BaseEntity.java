package com.hsp.common.entity;

import com.hsp.common.tenancy.SocietyContext;
import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import java.util.UUID;
import org.hibernate.annotations.TenantId;

/**
 * Base of every society-scoped entity (BR-1). {@code societyId} is Hibernate's tenant discriminator: it is filled on
 * insert and added to every query and load-by-id (ADR-005). Saving without a society in context is refused.
 */
@MappedSuperclass
public abstract class BaseEntity extends AuditedEntity {

    @TenantId
    @Column(name = "society_id", nullable = false, updatable = false)
    private UUID societyId;

    public UUID getSocietyId() {
        return societyId;
    }

    @PrePersist
    void requireSocietyContext() {
        SocietyContext.require();
    }
}
