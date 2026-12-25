package com.hsp.common.storage.internal;

import com.hsp.common.entity.HspRepository;
import com.hsp.common.storage.StoredFileInfo;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The rows of {@code stored_file}, always of the current society. */
@Transactional(readOnly = true)
public interface StoredFileRepository extends HspRepository<StoredFile, UUID> {

    /** Files of this purpose that this person uploaded and that no record uses yet; expired ones do not count (AC-2.13). */
    @Query("""
            select count(f) from StoredFile f
             where f.uploadedByMemberId = :member and f.purpose = :purpose and f.status = FileStatus.PENDING and f.createdAt > :after""")
    long countWaiting(UUID member, String purpose, Instant after);

    /** Everything a save of this owner may touch, locked in one order, so two saves never wait for each other in a circle. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Transactional(propagation = Propagation.MANDATORY)
    @Query("""
            select f from StoredFile f
             where f.id in :ids or (f.ownerType = :ownerType and f.ownerId = :ownerId and f.status = FileStatus.ATTACHED)
             order by f.id""")
    List<StoredFile> lockForAttach(Collection<UUID> ids, String ownerType, UUID ownerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Transactional(propagation = Propagation.MANDATORY)
    Optional<StoredFile> findWithLockById(UUID id);

    /** Plain values, not entities: a feature may ask for these before it saves, and must not see or write back old rows. */
    @Query("""
            select new com.hsp.common.storage.internal.StoredFileRepository$Row(f.id, f.kind, f.sizeBytes, f.width, f.height, f.position)
              from StoredFile f where f.ownerType = :ownerType and f.ownerId = :ownerId and f.status = FileStatus.ATTACHED order by f.position""")
    List<Row> attachedTo(String ownerType, UUID ownerId);

    @Query("""
            select new com.hsp.common.storage.internal.StoredFileRepository$Row(f.id, f.kind, f.sizeBytes, f.width, f.height, f.position)
              from StoredFile f where f.ownerType = :ownerType and f.ownerId in :ownerIds and f.status = FileStatus.ATTACHED""")
    List<Row> attachedToAny(String ownerType, Collection<UUID> ownerIds);

    @Query("""
            select new com.hsp.common.storage.internal.StoredFileRepository$Count(f.ownerId, f.kind, count(f))
              from StoredFile f where f.ownerType = :ownerType and f.ownerId in :ownerIds and f.status = FileStatus.ATTACHED group by f.ownerId, f.kind""")
    List<Count> countAttached(String ownerType, Collection<UUID> ownerIds);

    /** For {@link FilePurgeJob}: abandoned uploads, oldest first. A row that a save holds right now is waited for and looked at again. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Transactional(propagation = Propagation.MANDATORY)
    @Query("select f from StoredFile f where f.status = FileStatus.PENDING and f.createdAt < :before order by f.createdAt")
    List<StoredFile> lockExpired(Instant before, Limit limit);

    /** For {@link FilePurgeJob}: files whose bytes must go. The ones that failed least come first, so a bad one never blocks the others. */
    @Query("""
            select new com.hsp.common.storage.internal.StoredFileRepository$Doomed(f.id, f.purpose) from StoredFile f
             where f.status = FileStatus.REMOVED and (f.removeReason <> RemoveReason.UPLOAD_FAILED or f.removedAt < :failedBefore)
             order by f.purgeAttempts, f.removedAt""")
    List<Doomed> doomed(Instant failedBefore, Limit limit);

    @Query("select count(f) from StoredFile f where f.status = FileStatus.REMOVED and f.removedAt < :before")
    long countRemovedBefore(Instant before);

    record Doomed(UUID id, String purpose) {}

    record Row(UUID id, com.hsp.common.storage.FileKind kind, int sizeBytes, Integer width, Integer height, Short position) {
        public StoredFileInfo info() {
            return new StoredFileInfo(id, kind, sizeBytes, width, height, position == null ? null : position.intValue());
        }
    }

    record Count(UUID ownerId, com.hsp.common.storage.FileKind kind, long files) {}
}
