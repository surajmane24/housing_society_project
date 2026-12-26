package com.hsp.common.storage.internal;

import com.hsp.common.export.ExportTries;
import com.hsp.common.storage.internal.StoredFileRepository.Doomed;
import com.hsp.common.tenancy.SocietyContext;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The real deletion of files (AC-2.10, F-007 design 5.1.6): every hour at :20 and three minutes after a start. An upload that no record used
 * within {@code pending-ttl} is removed, and the bytes of every removed file are deleted from the storage. A row becomes {@code PURGED} only
 * after the storage said that the object is not there any more. Safe to run twice and on two servers: deleting twice is no error, and the
 * status is read again under a lock. The storage is never called while a database transaction is open.
 */
@Component
@EnableScheduling
public class FilePurgeJob {

    private static final Logger log = LoggerFactory.getLogger(FilePurgeJob.class);

    static final int BATCH = 200;
    /** This many failures in a row: the storage is down, so the rest waits for the next run instead of 10 seconds each. */
    static final int GIVE_UP_AFTER = 5;
    /** After a save can no longer use a file, and past any small difference between the clocks of server and database. */
    private static final Duration MARGIN = Duration.ofMinutes(1);
    /** The bytes of a failed upload may still be on their way when it is given up. */
    private static final Duration FAILED_UPLOAD_REST = Duration.ofMinutes(1);
    private static final Duration OVERDUE = Duration.ofHours(23);

    /** What one run did. {@code overdue}: removed more than 23 hours ago and still in the storage. */
    public record Result(int expired, int purged, int failed, long overdue) {}

    private final StoredFileStore societies;
    private final StoredFileRepository files;
    private final ObjectStore store;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final StorageProperties properties;
    private final UploadTries tries;
    private final ExportTries exports;
    private final boolean enabled;

    public FilePurgeJob(StoredFileStore societies, StoredFileRepository files, ObjectStore store, TransactionTemplate tx, Clock clock,
            StorageProperties properties, UploadTries tries, ExportTries exports, @Value("${hsp.storage.purge-enabled:true}") boolean enabled) {
        this.societies = societies;
        this.files = files;
        this.store = store;
        this.tx = tx;
        this.clock = clock;
        this.properties = properties;
        this.tries = tries;
        this.exports = exports;
        this.enabled = enabled;
    }

    @Scheduled(cron = "${hsp.storage.purge-cron:0 20 * * * *}", zone = "Asia/Kolkata")
    public void everyHour() {
        if (enabled) {
            runOnce();
        }
    }

    @Scheduled(initialDelay = 3, timeUnit = TimeUnit.MINUTES)
    public void afterStart() {
        if (enabled) {
            runOnce();
        }
    }

    public Result runOnce() {
        forgetOldTries();
        Instant now = clock.instant();
        Instant expiredBefore = now.minus(properties.pendingTtl()).minus(MARGIN);
        Run run = new Run();
        for (UUID society : societies.societiesWithWork(expiredBefore)) {
            try {
                SocietyContext.runAs(society, () -> {
                    work(society, now, expiredBefore, run);
                    return null;
                });
            } catch (RuntimeException e) {
                // one society with a problem never stops the next
                log.error("File purge: society {} failed", society, e);
            }
        }
        if (run.overdue > 0) {
            log.error("File purge: {} removed files are still in the storage after more than {} hours", run.overdue, OVERDUE.toHours());
        }
        if (run.expired + run.purged + run.failed > 0) {
            log.info("File purge: {} abandoned uploads, {} files deleted, {} not deleted", run.expired, run.purged, run.failed);
        }
        return new Result(run.expired, run.purged, run.failed, run.overdue);
    }

    /** B-063 and F-012 RF-7: tries that no limit looks at any more. A problem here never stops the work on the files. */
    private void forgetOldTries() {
        try {
            tries.purge();
        } catch (RuntimeException e) {
            log.error("File purge: the old upload tries could not be deleted", e);
        }
        try {
            exports.purge();
        } catch (RuntimeException e) {
            log.error("File purge: the old export counts could not be deleted", e);
        }
    }

    private static final class Run {
        int expired;
        int purged;
        int failed;
        int failedInARow;
        long overdue;
    }

    private void work(UUID society, Instant now, Instant expiredBefore, Run run) {
        run.expired += tx.execute(status -> {
            List<StoredFile> expired = files.lockExpired(expiredBefore, Limit.of(BATCH));
            expired.forEach(f -> f.remove(RemoveReason.EXPIRED, now));
            return expired.size();
        });
        for (Doomed f : files.doomed(now.minus(FAILED_UPLOAD_REST), Limit.of(BATCH))) {
            if (run.failedInARow >= GIVE_UP_AFTER) {
                break;
            }
            boolean gone = delete(StoredFile.objectKey(properties.keyPrefix(), society, f.purpose(), f.id()), f.id());
            tx.executeWithoutResult(status -> files.findWithLockById(f.id()).filter(x -> x.getStatus() == FileStatus.REMOVED).ifPresent(x -> {
                if (gone) {
                    x.markPurged(clock.instant());
                } else {
                    x.countPurgeAttempt();
                }
            }));
            if (gone) {
                run.purged++;
                run.failedInARow = 0;
            } else {
                run.failed++;
                run.failedInARow++;
            }
        }
        run.overdue += files.countRemovedBefore(now.minus(OVERDUE));
    }

    /** True only when the storage confirms that nothing is there any more. */
    private boolean delete(String key, UUID id) {
        try {
            store.delete(key);
            if (!store.exists(key)) {
                return true;
            }
            log.warn("File purge: file {} is still in the storage after its deletion", id);
        } catch (ObjectStoreException e) {
            log.warn("File purge: file {} could not be deleted: {}", id, e.getMessage());
        }
        return false;
    }
}
