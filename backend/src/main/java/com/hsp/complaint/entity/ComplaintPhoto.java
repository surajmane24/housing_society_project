package com.hsp.complaint.entity;

import com.hsp.common.entity.BaseEntity;
import com.hsp.common.storage.FileKind;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.SQLRestriction;

/**
 * Which stored file belongs to which complaint, comment or note, and what became of it (requirements 5.3, V25). The id is the
 * id of the stored file, so the row is written by {@code ComplaintStore.addPhoto} and never by saving an entity, which would make an id of its own.
 */
@Entity
@Table(name = "complaint_photo")
@SQLRestriction("deleted_at IS NULL")
public class ComplaintPhoto extends BaseEntity {

    @Column(name = "complaint_id", nullable = false, updatable = false)
    private UUID complaintId;

    /** Null for a photo of the complaint itself. */
    @Column(name = "entry_id", updatable = false)
    private UUID entryId;

    @Enumerated(EnumType.STRING)
    @Column(name = "audience", nullable = false, updatable = false, length = 8)
    private EntryAudience audience;

    @Column(name = "position", nullable = false, updatable = false)
    private short position;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, updatable = false, length = 10)
    private FileKind kind;

    @Column(name = "uploaded_by_member_id", nullable = false, updatable = false)
    private UUID uploadedByMemberId;

    @Column(name = "removed_at")
    private Instant removedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "removed_how", length = 10)
    private RemovedHow removedHow;

    protected ComplaintPhoto() {}

    /** Who and why is an entry of its own, for handlers only. */
    public void remove(RemovedHow how, Instant at) {
        removedAt = at;
        removedHow = how;
    }

    public UUID getComplaintId() { return complaintId; }
    public UUID getEntryId() { return entryId; }
    public EntryAudience getAudience() { return audience; }
    public int getPosition() { return position; }
    public FileKind getKind() { return kind; }
    public UUID getUploadedByMemberId() { return uploadedByMemberId; }
    public Instant getRemovedAt() { return removedAt; }
    public RemovedHow getRemovedHow() { return removedHow; }

    /** The id only: no text, name or place may end up in a log (design 5.6). */
    @Override
    public String toString() {
        return "ComplaintPhoto[" + getId() + "]";
    }
}
