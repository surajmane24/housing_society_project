package com.hsp.common.storage.internal;

import com.hsp.common.entity.BaseEntity;
import com.hsp.common.storage.FileKind;
import com.hsp.common.storage.OwnerRef;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.SQLRestriction;

/**
 * One stored file (V21). The row is the only way to the object in the storage: its key is made from society, purpose and id of the row.
 * There is no field for the name the user gave (AC-2.5). A row is never deleted; {@link FileStatus#PURGED} is the proof that the bytes are
 * gone. The status changes only through the methods below, which keep the shape the database checks ({@code ck_stored_file_shape}).
 */
@Entity
@Table(name = "stored_file")
@SQLRestriction("deleted_at IS NULL")
public class StoredFile extends BaseEntity {

    @Column(name = "purpose", nullable = false, updatable = false, length = 30)
    private String purpose;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, updatable = false, length = 10)
    private FileKind kind;

    @Column(name = "size_bytes", nullable = false, updatable = false)
    private int sizeBytes;

    @Column(name = "sha256", nullable = false, updatable = false, length = 64)
    private String sha256;

    @Column(name = "width", updatable = false)
    private Integer width;

    @Column(name = "height", updatable = false)
    private Integer height;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private FileStatus status;

    @Column(name = "uploaded_by_member_id", nullable = false, updatable = false)
    private UUID uploadedByMemberId;

    @Column(name = "stored_at")
    private Instant storedAt;

    /** V39: "CLEAN" for every PDF stored since then, null for a picture and for a PDF from before. */
    @Column(name = "scan_result", updatable = false, length = 10)
    private String scanResult;

    @Column(name = "scanned_at", updatable = false)
    private Instant scannedAt;

    @Column(name = "owner_type", length = 30)
    private String ownerType;

    @Column(name = "owner_id")
    private UUID ownerId;

    @Column(name = "position")
    private Short position;

    @Column(name = "attached_at")
    private Instant attachedAt;

    @Column(name = "removed_at")
    private Instant removedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "remove_reason", length = 20)
    private RemoveReason removeReason;

    @Column(name = "purged_at")
    private Instant purgedAt;

    @Column(name = "purge_attempts", nullable = false)
    private int purgeAttempts;

    protected StoredFile() {}

    /**
     * A new upload: the storage has not confirmed the bytes yet, so it can be neither attached nor read.
     *
     * @param foundCleanAt when the virus check found nothing; null for a picture. The database refuses a PDF without it ({@code ck_stored_file_pdf_scanned})
     */
    public StoredFile(String purpose, FileKind kind, int sizeBytes, String sha256, Integer width, Integer height, UUID uploadedByMemberId, Instant foundCleanAt) {
        this.purpose = purpose;
        this.kind = kind;
        this.sizeBytes = sizeBytes;
        this.sha256 = sha256;
        this.width = width;
        this.height = height;
        this.uploadedByMemberId = uploadedByMemberId;
        this.scanResult = foundCleanAt == null ? null : "CLEAN";
        this.scannedAt = foundCleanAt;
        this.status = FileStatus.PENDING;
    }

    public void markStored(Instant at) {
        require(status == FileStatus.PENDING, "stored");
        this.storedAt = at;
    }

    public void attachTo(OwnerRef owner, int position, Instant at) {
        require(status == FileStatus.PENDING && storedAt != null, "attached");
        this.status = FileStatus.ATTACHED;
        this.ownerType = owner.type();
        this.ownerId = owner.id();
        this.position = (short) position;
        this.attachedAt = at;
    }

    /** Another place in the same record. */
    public void moveTo(int position) {
        require(status == FileStatus.ATTACHED, "moved");
        this.position = (short) position;
    }

    /** Nobody can read the file from now on; the owner stays on the row as history. */
    public void remove(RemoveReason reason, Instant at) {
        require(status == FileStatus.PENDING || status == FileStatus.ATTACHED, "removed");
        this.status = FileStatus.REMOVED;
        this.removeReason = reason;
        this.removedAt = at;
    }

    public void markPurged(Instant at) {
        require(status == FileStatus.REMOVED, "purged");
        this.status = FileStatus.PURGED;
        this.purgedAt = at;
    }

    public void countPurgeAttempt() {
        this.purgeAttempts++;
    }

    private void require(boolean allowed, String change) {
        if (!allowed) {
            throw new IllegalStateException("File " + getId() + " is " + status + " and cannot be " + change);
        }
    }

    /** Where the bytes are (ADR-017 rule 3): ids only, nothing a caller sends. */
    public static String objectKey(String prefix, UUID society, String purpose, UUID id) {
        return prefix + "/" + society + "/" + purpose + "/" + id;
    }

    /** Confirmed by the storage and free: the only files that may be attached or taken back. */
    public boolean isStoredAndUnattached() {
        return status == FileStatus.PENDING && storedAt != null;
    }

    public boolean isAttachedTo(OwnerRef owner) {
        return status == FileStatus.ATTACHED && owner.type().equals(ownerType) && owner.id().equals(ownerId);
    }

    public String getPurpose() {
        return purpose;
    }

    public FileKind getKind() {
        return kind;
    }

    public int getSizeBytes() {
        return sizeBytes;
    }

    public String getSha256() {
        return sha256;
    }

    public Integer getWidth() {
        return width;
    }

    public Integer getHeight() {
        return height;
    }

    public FileStatus getStatus() {
        return status;
    }

    public UUID getUploadedByMemberId() {
        return uploadedByMemberId;
    }

    public Instant getStoredAt() {
        return storedAt;
    }

    public Integer getPosition() {
        return position == null ? null : position.intValue();
    }

    public Instant getRemovedAt() {
        return removedAt;
    }

    public RemoveReason getRemoveReason() {
        return removeReason;
    }

    public int getPurgeAttempts() {
        return purgeAttempts;
    }
}
