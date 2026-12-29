package com.hsp.common.storage;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.HspException;
import com.hsp.common.error.ValidationFailedException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.storage.internal.FileUploadCheck;
import com.hsp.common.storage.internal.FileUploadCheck.Checked;
import com.hsp.common.storage.internal.ObjectStore;
import com.hsp.common.storage.internal.ObjectStoreException;
import com.hsp.common.storage.internal.RemoveReason;
import com.hsp.common.storage.internal.StorageProperties;
import com.hsp.common.storage.internal.StoredFile;
import com.hsp.common.storage.internal.StoredFileRepository;
import com.hsp.common.storage.internal.UploadTries;
import com.hsp.common.storage.internal.UploadTurns;
import com.hsp.common.tenancy.SocietyContext;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Files of any feature: bills, complaint photos, documents (ADR-017, F-007 design 2.2 and 5.1). A feature brings a {@link FilePolicy} and
 * an {@link OwnerRef} and gets checked, cleaned, private files:
 * <ol>
 *   <li>{@link #upload}: the file is checked, cleaned and stored; it belongs to nobody and nobody can read it;</li>
 *   <li>{@link #attach} inside the transaction that saves the record: the record now has exactly these files;</li>
 *   <li>{@link #read} after the feature decided that the caller may see the record.</li>
 * </ol>
 * No method takes a society, a key of the storage, a file name or a content type. {@code upload} and {@code read} talk to the storage,
 * which may take seconds, so they refuse to run inside a transaction; {@code attach} touches the database only.
 */
@Service
public class FileStorageService {

    private final StoredFileRepository files;
    private final ObjectStore store;
    private final FileUploadCheck check;
    private final AdvisoryLock locks;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final StorageProperties properties;
    private final UploadTries tries;
    private final UploadTurns turns;
    private final FileScanner scanner;
    private final AuditLog audit;

    public FileStorageService(StoredFileRepository files, ObjectStore store, FileUploadCheck check, AdvisoryLock locks, TransactionTemplate tx, Clock clock,
            StorageProperties properties, UploadTries tries, UploadTurns turns, FileScanner scanner, AuditLog audit) {
        this.files = files;
        this.store = store;
        this.check = check;
        this.locks = locks;
        this.tx = tx;
        this.clock = clock;
        this.properties = properties;
        this.tries = tries;
        this.turns = turns;
        this.scanner = scanner;
        this.audit = audit;
    }

    /**
     * Checks, cleans and stores one file. It waits, unattached, for {@code hsp.storage.pending-ttl} and is then deleted. Every call is a
     * try that counts towards 60 an hour, whatever becomes of it (B-063), and one person's files are worked on one after the other. A PDF is
     * stored only when the virus check found nothing in it (B-065).
     *
     * @throws FileRefusal  the content is not accepted (422 with the reason)
     * @throws HspException {@code FILE_TOO_LARGE}, {@code FILE_LIMIT_REACHED}, {@code RATE_LIMITED}, {@code FILE_STORAGE_UNAVAILABLE},
     *                      {@code FILE_SCAN_UNAVAILABLE}
     */
    public StoredFileInfo upload(FilePolicy policy, CurrentUser caller, byte[] bytes) {
        try {
            return keep(policy, caller, bytes);
        } catch (FileRefusal e) {
            throw e.at(policy);
        }
    }

    private StoredFileInfo keep(FilePolicy policy, CurrentUser caller, byte[] bytes) {
        requireNoTransaction("upload");
        UUID society = SocietyContext.require();
        UUID member = caller.memberId();
        tries.take(member); // first, with its own commit: nothing has looked at the file yet
        if (bytes == null || bytes.length == 0) {
            throw new FileRefusal(FileRefusal.Reason.EMPTY);
        }
        if (bytes.length > policy.maxBytes()) {
            throw tooLarge();
        }
        requireRoom(policy, member); // before the expensive work; counted again under the lock below
        Accepted accepted = turns.oneAtATime(member, () -> accept(policy, member, bytes));
        Checked file = accepted.file();
        if (file.bytes().length > policy.maxBytes()) {
            throw tooLarge();
        }
        UUID id = tx.execute(status -> {
            locks.lock(UploadTries.lockKey(society, member));
            requireRoom(policy, member);
            return files.saveAndFlush(new StoredFile(policy.purpose(), file.kind(), file.bytes().length, file.sha256(), file.width(), file.height(), member,
                    accepted.foundCleanAt())).getId();
        });
        try {
            store.put(key(society, policy.purpose(), id), file.bytes(), file.kind().contentType());
        } catch (RuntimeException e) {
            // something may have arrived: the row keeps the key, and FilePurgeJob deletes the object
            tx.executeWithoutResult(status -> files.findWithLockById(id).ifPresent(f -> f.remove(RemoveReason.UPLOAD_FAILED, clock.instant())));
            throw notAvailable(id, e);
        }
        return tx.execute(status -> {
            StoredFile f = files.findWithLockById(id).orElseThrow(FileStorageService::notFound);
            f.markStored(clock.instant());
            return info(f);
        });
    }

    /** @param foundCleanAt null for a picture */
    private record Accepted(Checked file, Instant foundCleanAt) {}

    /** What may be stored. Without a transaction and without a connection of the database: a scan may take 32 seconds. */
    private Accepted accept(FilePolicy policy, UUID member, byte[] bytes) {
        Checked file = checked(policy, member, bytes);
        if (file.kind().isPicture()) {
            return new Accepted(file, null); // made anew, so nothing of a stranger is left in it
        }
        return switch (scanner.scan(file.bytes())) {
            case CLEAN -> new Accepted(file, clock.instant());
            case INFECTED -> {
                UUID society = SocietyContext.require();
                tx.executeWithoutResult(status -> audit.record(AuditAction.FILE_REFUSED_BY_SCAN, society, new AuditLog.Target("member", member), Map.of()));
                throw new FileRefusal(FileRefusal.Reason.VIRUS);
            }
            case NOT_AVAILABLE -> throw new HspException(ErrorCode.FILE_SCAN_UNAVAILABLE, "A PDF was refused: the virus check is not available");
        };
    }

    /** B-004 (F-009 SEC-2): somebody whose pictures end at the time limit again and again keeps the few places for pictures busy, so he gets none for a while. */
    private Checked checked(FilePolicy policy, UUID member, byte[] bytes) {
        if (FileUploadCheck.isPicture(bytes)) {
            tries.requirePictureRoom(member);
        }
        try {
            return check.check(bytes, policy);
        } catch (FileRefusal e) {
            if (e.reason() == FileRefusal.Reason.TOOK_TOO_LONG) {
                tries.countAtTheTimeLimit(member);
            }
            throw e;
        }
    }

    /** The person took back a file that was never saved. Unreadable at once (it always was); the bytes go with the next purge run. */
    @Transactional
    public void discard(FilePolicy policy, CurrentUser caller, UUID fileId) {
        StoredFile f = files.findWithLockById(fileId).filter(x -> isWaitingFor(x, policy, caller.memberId())).orElseThrow(FileStorageService::notFound);
        f.remove(RemoveReason.DISCARDED, clock.instant());
    }

    /**
     * Gives the owner exactly these files in exactly this order, in the transaction of the feature: the place of a file is its place in the list
     * (B-069); when files are only taken away, the order is the same and the others keep their number. A file is already there, or new (uploaded by this person, for this purpose, not expired); the others are removed and unreadable
     * from now on. Any other id is {@code FILE_NOT_FOUND}, whatever the reason, and nothing of the save happens.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public AttachResult attach(FilePolicy policy, OwnerRef owner, List<UUID> fileIds, UUID memberId) {
        List<UUID> wanted = requireValid(policy, fileIds);
        List<StoredFile> rows = files.lockForAttach(wanted, owner.type(), owner.id());
        Map<UUID, StoredFile> byId = rows.stream().collect(Collectors.toMap(StoredFile::getId, f -> f));
        Instant now = clock.instant();
        Instant oldest = now.minus(properties.pendingTtl());
        for (UUID id : wanted) {
            StoredFile f = byId.get(id);
            boolean allowed = f != null && (f.isAttachedTo(owner) || isWaitingFor(f, policy, memberId) && f.getCreatedAt().isAfter(oldest));
            if (!allowed) {
                throw notFound();
            }
        }
        Set<UUID> keep = Set.copyOf(wanted);
        List<StoredFile> gone = rows.stream().filter(f -> !keep.contains(f.getId())).toList();
        List<StoredFile> added = wanted.stream().map(byId::get).filter(f -> !f.isAttachedTo(owner)).toList();
        List<StoredFile> kept = wanted.stream().map(byId::get).filter(f -> f.isAttachedTo(owner)).toList();
        boolean reordered = !kept.equals(kept.stream().sorted(Comparator.comparing(StoredFile::getPosition)).toList());
        gone.forEach(f -> f.remove(RemoveReason.DETACHED, now));
        files.flush(); // the places are free in the database before somebody else gets them (unique index)
        if (!added.isEmpty() || reordered) {
            move(kept, f -> wanted.indexOf(f.getId()) + 1);
            added.forEach(f -> f.attachTo(owner, wanted.indexOf(f.getId()) + 1, now));
            files.flush();
        }
        return new AttachResult(added.size(), gone.size(), kept.size(), reordered);
    }

    /** One file after the other, each to a place that is free: the unique index looks at every single row. When all wait for each other, one steps aside. */
    private void move(List<StoredFile> kept, ToIntFunction<StoredFile> target) {
        Set<Integer> taken = kept.stream().map(StoredFile::getPosition).collect(Collectors.toCollection(HashSet::new));
        List<StoredFile> waiting = new ArrayList<>(kept);
        while (true) {
            waiting.removeIf(f -> f.getPosition() == target.applyAsInt(f));
            if (waiting.isEmpty()) {
                return;
            }
            StoredFile next = waiting.stream().filter(f -> !taken.contains(target.applyAsInt(f))).findFirst().orElse(null);
            int place;
            if (next != null) {
                place = target.applyAsInt(next);
            } else {
                next = waiting.getFirst();
                place = IntStream.rangeClosed(1, FilePolicy.HARD_MAX_PER_OWNER).filter(p -> !taken.contains(p)).max().orElseThrow();
            }
            taken.remove(next.getPosition());
            taken.add(place);
            next.moveTo(place);
            files.flush();
        }
    }

    /** The files of one record, by place. */
    @Transactional(readOnly = true)
    public List<StoredFileInfo> filesOf(OwnerRef owner) {
        return files.attachedTo(owner.type(), owner.id()).stream().map(StoredFileRepository.Row::info).toList();
    }

    /** The files of several records of one type, in one read and in no order; for a screen that shows them all. */
    @Transactional(readOnly = true)
    public List<StoredFileInfo> filesOf(String ownerType, Collection<UUID> ownerIds) {
        return ownerIds.isEmpty() ? List.of() : files.attachedToAny(ownerType, ownerIds).stream().map(StoredFileRepository.Row::info).toList();
    }

    /** How many files each of these records has (one query for a page of a list); 0 for a record without files. */
    @Transactional(readOnly = true)
    public Map<UUID, Integer> countsOf(String ownerType, Collection<UUID> ownerIds) {
        return countsByKind(ownerType, ownerIds).entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, e -> e.getValue().values().stream().mapToInt(Integer::intValue).sum()));
    }

    /** The same, by kind: "2 pictures, 1 PDF" (F-008 AC-8.1). A record without files has an empty map; a kind it does not have is absent. */
    @Transactional(readOnly = true)
    public Map<UUID, Map<FileKind, Integer>> countsByKind(String ownerType, Collection<UUID> ownerIds) {
        if (ownerIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Map<FileKind, Integer>> found = files.countAttached(ownerType, ownerIds).stream()
                .collect(Collectors.groupingBy(StoredFileRepository.Count::ownerId, Collectors.toMap(StoredFileRepository.Count::kind, c -> (int) c.files())));
        return ownerIds.stream().distinct().collect(Collectors.toMap(id -> id, id -> found.getOrDefault(id, Map.of())));
    }

    /**
     * The bytes of a file of this record. The caller of this method has already decided that the user may see the record. Bytes that are not
     * exactly the saved ones are never handed out.
     */
    public FileContent read(OwnerRef owner, UUID fileId) {
        requireNoTransaction("read");
        StoredFile f = files.findById(fileId).filter(x -> x.isAttachedTo(owner)).orElseThrow(FileStorageService::notFound);
        Optional<byte[]> bytes;
        try {
            bytes = store.get(key(f.getSocietyId(), f.getPurpose(), f.getId()));
        } catch (ObjectStoreException e) {
            throw notAvailable(fileId, e);
        }
        if (bytes.isEmpty()) {
            throw new HspException(ErrorCode.FILE_STORAGE_UNAVAILABLE, "File " + fileId + ": the object is not in the storage");
        }
        if (bytes.get().length != f.getSizeBytes() || !FileUploadCheck.sha256(bytes.get()).equals(f.getSha256())) {
            throw new HspException(ErrorCode.FILE_STORAGE_UNAVAILABLE, "File " + fileId + ": the object is not the one that was saved");
        }
        return new FileContent(info(f), bytes.get());
    }

    private String key(UUID society, String purpose, UUID id) {
        return StoredFile.objectKey(properties.keyPrefix(), society, purpose, id);
    }

    private void requireRoom(FilePolicy policy, UUID member) {
        if (files.countWaiting(member, policy.purpose(), clock.instant().minus(properties.pendingTtl())) >= policy.maxPendingPerUploader()) {
            throw new HspException(ErrorCode.FILE_LIMIT_REACHED, "Too many unattached files").with("max", policy.maxPendingPerUploader());
        }
    }

    /** The size is looked at first, so a list of 40,000 ids costs nothing (AC-9.7). */
    private static List<UUID> requireValid(FilePolicy policy, List<UUID> fileIds) {
        List<UUID> ids = fileIds == null ? List.of() : fileIds;
        FieldViolation problem = null;
        if (ids.size() > policy.maxPerOwner()) {
            problem = FieldViolation.size("fileIds", 0, policy.maxPerOwner());
        } else if (ids.stream().anyMatch(java.util.Objects::isNull)) {
            problem = new FieldViolation("fileIds", "validation.invalid");
        } else if (new HashSet<>(ids).size() != ids.size()) {
            problem = new FieldViolation("fileIds", "validation.duplicate");
        }
        if (problem != null) {
            throw new ValidationFailedException("The list of files is not valid", List.of(problem));
        }
        return ids;
    }

    private static boolean isWaitingFor(StoredFile f, FilePolicy policy, UUID member) {
        return f.isStoredAndUnattached() && f.getPurpose().equals(policy.purpose()) && f.getUploadedByMemberId().equals(member);
    }

    private static StoredFileInfo info(StoredFile f) {
        return new StoredFileInfo(f.getId(), f.getKind(), f.getSizeBytes(), f.getWidth(), f.getHeight(), f.getPosition());
    }

    private static void requireNoTransaction(String method) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("FileStorageService." + method + " calls the storage and must not run inside a transaction");
        }
    }

    private static HspException tooLarge() {
        return new HspException(ErrorCode.FILE_TOO_LARGE, "The file is larger than the policy allows");
    }

    private static HspException notFound() {
        return new HspException(ErrorCode.FILE_NOT_FOUND, "No such file for this caller and owner");
    }

    private static HspException notAvailable(UUID fileId, RuntimeException e) {
        String why = e instanceof ObjectStoreException ? e.getMessage() : e.getClass().getSimpleName();
        return new HspException(ErrorCode.FILE_STORAGE_UNAVAILABLE, "File " + fileId + ": " + why);
    }
}
