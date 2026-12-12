package com.hsp.common.entity;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * The standard column block minus the society (docs/features/F-001-project-setup/02-design.md section 4):
 * id, audit columns, soft delete, version. Platform-level tables (no society) extend this directly;
 * every society table extends {@link BaseEntity}. Subclasses must carry
 * {@code @SQLRestriction("deleted_at IS NULL")} (enforced by an ArchUnit rule).
 */
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class AuditedEntity {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.RANDOM)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @CreatedBy
    @Column(name = "created_by", nullable = false, updatable = false, length = 64)
    private String createdBy;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @LastModifiedBy
    @Column(name = "updated_by", nullable = false, length = 64)
    private String updatedBy;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "deleted_by", length = 64)
    private String deletedBy;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    public UUID getId() {
        return id;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public String getDeletedBy() {
        return deletedBy;
    }

    public long getVersion() {
        return version;
    }

    /** Derived from {@code deleted_at}: there is no separate flag column. */
    public boolean isDeleted() {
        return deletedAt != null;
    }

    /** Used by the repository's soft delete. Nobody else should call it. */
    void markDeleted(Instant at, String by) {
        this.deletedAt = at;
        this.deletedBy = by;
    }

    /**
     * Optimistic-lock check for updates that arrive from a client (Q6: reject the second save). Compare the version
     * the client loaded with the current one; a mismatch becomes 409 CONCURRENT_MODIFICATION.
     */
    public void requireVersion(Long expected) {
        if (expected == null) {
            throw new HspException(ErrorCode.BAD_REQUEST, "version is required for an update");
        }
        if (expected != version) {
            throw new OptimisticLockingFailureException(
                    getClass().getSimpleName() + " " + id + " is at version " + version + ", client sent " + expected);
        }
    }
}
