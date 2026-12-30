package com.hsp.common.storage.internal;

import com.hsp.common.audit.AuditLog;
import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.export.ExportTries;
import com.hsp.common.limit.ActionLimiter;
import com.hsp.common.limit.LimitProperties;
import com.hsp.common.storage.FilePolicy;
import com.hsp.common.storage.FileScanner;
import com.hsp.common.storage.FileStorageService;
import com.hsp.common.storage.FileStorageSupport;
import com.hsp.common.storage.StoredFileInfo;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** B-063: servers of the test's own (each with its own turns, all on one database) and a check that counts who reaches it. */
abstract class UploadTriesSupport extends FileStorageSupport {

    @Autowired StoredFileRepository files;
    @Autowired AdvisoryLock locks;
    @Autowired JdbcClient jdbc;
    @Autowired MutableClock clock;
    @Autowired StorageProperties properties;
    @Autowired UploadTries tries;
    @Autowired ExportTries exports;
    @Autowired ActionLimiter limiter;
    @Autowired LimitProperties limits;
    @Autowired FileScanner scanner;
    @Autowired AuditLog audit;

    /** The real check behind a counter. It also proves that no transaction and no connection is held while a file is worked on. */
    static class CountingCheck extends FileUploadCheck {

        final AtomicInteger calls = new AtomicInteger();
        final AtomicInteger most = new AtomicInteger();
        private final AtomicInteger now = new AtomicInteger();

        CountingCheck(ImageCleaner images) {
            super(images);
        }

        @Override
        public Checked check(byte[] sent, FilePolicy policy) {
            calls.incrementAndGet();
            most.accumulateAndGet(now.incrementAndGet(), Math::max);
            try {
                if (TransactionSynchronizationManager.isActualTransactionActive() || !TransactionSynchronizationManager.getResourceMap().isEmpty()) {
                    throw new AssertionError("a database connection is held while a file is worked on");
                }
                return super.check(sent, policy);
            } finally {
                now.decrementAndGet();
            }
        }
    }

    CountingCheck countingCheck(Duration decodeLimit) {
        return new CountingCheck(new ImageCleaner(properties, decodeLimit));
    }

    FileStorageService server(FileUploadCheck check, UploadTurns turns) {
        return new FileStorageService(files, store, check, locks, tx, clock, properties, new UploadTries(jdbc, locks, tx, clock, limiter, limits), turns, scanner, audit);
    }

    StoredFileInfo upload(FileStorageService server, LoggedIn who, FilePolicy policy, byte[] bytes) {
        return SocietyContext.runAs(who.society().getId(), () -> server.upload(policy, user(who), bytes));
    }

    void take(LoggedIn who) {
        SocietyContext.runAs(who.society().getId(), () -> {
            tries.take(who.member().getId());
            return null;
        });
    }

    int counted(LoggedIn who) {
        return db.queryForObject("select count(*) from upload_attempt where society_id = ? and member_id = ?", Integer.class, who.society().getId(), who.member().getId());
    }
}
