package com.hsp.common.storage;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.audit.AuditLog;
import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.storage.internal.FileUploadCheck;
import com.hsp.common.storage.internal.ObjectStore;
import com.hsp.common.storage.internal.S3ObjectStore;
import com.hsp.common.storage.internal.StorageProperties;
import com.hsp.common.storage.internal.StoredFileRepository;
import com.hsp.common.storage.internal.UploadTries;
import com.hsp.common.storage.internal.UploadTurns;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.FaultyObjectStore.Call;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPhotos;
import com.hsp.common.testsupport.TestStorage;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import software.amazon.awssdk.core.sync.RequestBody;

/** AC-2.12 (design 10.1): the storage fails or lies. The person gets a clear "not now", and nothing wrong is saved or shown. */
class FileStorageFaultIT extends FileStorageSupport {

    @Autowired StoredFileRepository files;
    @Autowired FileUploadCheck check;
    @Autowired AdvisoryLock locks;
    @Autowired Clock clock;
    @Autowired UploadTries tries;
    @Autowired UploadTurns turns;
    @Autowired FileScanner scanner;
    @Autowired AuditLog audit;

    @Test
    void aFailedUploadLeavesNothingThatCouldBeSaved() {
        LoggedIn a = treasurer();
        store.failOn(Call.PUT);
        HspException e = refused(ErrorCode.FILE_STORAGE_UNAVAILABLE, () -> pdf(a));
        UUID id = db.queryForObject("select id from stored_file where society_id = ?", UUID.class, a.society().getId());
        assertThat(e.getMessage()).contains(id.toString()).doesNotContain(a.society().getId().toString());
        assertThat(row(id)).containsEntry("status", "REMOVED").containsEntry("remove_reason", "UPLOAD_FAILED").containsEntry("stored_at", null);
        store.repair();
        refused(ErrorCode.FILE_NOT_FOUND, () -> attach(a, expense(), id));
        // failed uploads take no room of the 20 waiting files
        pdf(a);
    }

    /** The bytes arrived and only the answer got lost: the row still knows the key, so the job can delete them. */
    @Test
    void aLostAnswerIsAFailedUploadWhoseBytesAreKnown() {
        LoggedIn a = treasurer();
        store.loseAnswerOfPut();
        refused(ErrorCode.FILE_STORAGE_UNAVAILABLE, () -> pdf(a));
        UUID id = db.queryForObject("select id from stored_file where society_id = ?", UUID.class, a.society().getId());
        assertThat(keysOf(a)).containsExactly(key(a, id));
        assertThat(status(id)).isEqualTo("REMOVED");
    }

    /** The details of the record do not need the storage; only the file itself answers "not now". */
    @Test
    void theRecordStillLoadsWhenTheStorageIsDown() {
        LoggedIn a = treasurer();
        OwnerRef owner = expense();
        UUID id = pdf(a);
        attach(a, owner, id);
        store.failOn(Call.values());
        refused(ErrorCode.FILE_STORAGE_UNAVAILABLE, () -> read(a, owner, id));
        assertThat(filesOf(a, owner)).hasSize(1);
        store.repair();
        assertThat(read(a, owner, id).bytes()).isNotEmpty();
    }

    @Test
    void anObjectDeletedOrChangedBehindOurBackIsNotSent() {
        LoggedIn a = treasurer();
        OwnerRef owner = expense();
        byte[] original = TestPhotos.pdf("100.00");
        UUID id = upload(a, original).id();
        attach(a, owner, id);

        byte[] sameLength = original.clone();
        sameLength[sameLength.length / 2] ^= 1;
        for (byte[] other : new byte[][] {sameLength, TestPhotos.pdf("a longer text"), new byte[0], new byte[FilePolicy.HARD_MAX_BYTES + 1]}) {
            TestStorage.client().putObject(r -> r.bucket(TestStorage.BUCKET).key(key(a, id)), RequestBody.fromBytes(other));
            refused(ErrorCode.FILE_STORAGE_UNAVAILABLE, () -> read(a, owner, id));
        }
        TestStorage.client().deleteObject(r -> r.bucket(TestStorage.BUCKET).key(key(a, id)));
        assertThat(refused(ErrorCode.FILE_STORAGE_UNAVAILABLE, () -> read(a, owner, id)).getMessage()).contains(id.toString()).doesNotContain("files/");
        assertThat(filesOf(a, owner)).hasSize(1);
    }

    /** The whole way with a server that is not there: an answer within 12 seconds, for a save and for a download. */
    @Test
    void aClosedPortIsAnAnswerWithin12Seconds() {
        LoggedIn a = treasurer();
        OwnerRef owner = expense();
        UUID id = pdf(a);
        attach(a, owner, id);
        StorageProperties closed = new StorageProperties("http://127.0.0.1:1", TestStorage.REGION, TestStorage.BUCKET, "a", "b", true, "files", false, null, null, null);
        ObjectStore down = new S3ObjectStore(closed);
        FileStorageService service = new FileStorageService(files, down, check, locks, tx, clock, closed, tries, turns, scanner, audit);
        Instant start = Instant.now();
        refused(ErrorCode.FILE_STORAGE_UNAVAILABLE, () -> SocietyContext.runAs(a.society().getId(), () -> service.read(owner, id)));
        assertThat(Duration.between(start, Instant.now())).isLessThan(Duration.ofSeconds(12));
        start = Instant.now();
        refused(ErrorCode.FILE_STORAGE_UNAVAILABLE, () -> SocietyContext.runAs(a.society().getId(), () -> service.upload(BILLS, user(a), TestPhotos.jpeg(500, 500))));
        assertThat(Duration.between(start, Instant.now())).isLessThan(Duration.ofSeconds(12));
    }
}
