package com.hsp.common.storage;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.storage.internal.FilePurgeJob;
import com.hsp.common.testsupport.FaultyObjectStore.Call;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestStorage;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** F-007 T-A5, AC-2.10: a removed or abandoned file is really gone, and the row says so only when it is true. */
@ExtendWith(OutputCaptureExtension.class)
class FilePurgeJobIT extends FileStorageSupport {

    @Autowired FilePurgeJob job;

    /** What other tests left behind goes first, so the numbers below are only about the files of the test. */
    @BeforeEach
    void cleanStart() {
        db.update("update stored_file set removed_at = now() - interval '2 minutes' where status = 'REMOVED'");
        while (job.runOnce().purged() > 0) {
            // the next batch
        }
        store.repair();
    }

    private UUID removed(LoggedIn a) {
        OwnerRef owner = expense();
        UUID id = pdf(a);
        attach(a, owner, id);
        attach(a, owner);
        return id;
    }

    @Test
    void aRemovedFileIsReallyGoneAfterTheJob() {
        LoggedIn a = treasurer();
        OwnerRef owner = expense();
        UUID gone = pdf(a);
        UUID stays = pdf(a);
        attach(a, owner, gone, stays);
        attach(a, owner, stays);
        refused(ErrorCode.FILE_NOT_FOUND, () -> read(a, owner, gone)); // at once, before the job
        assertThat(keysOf(a)).hasSize(2);

        assertThat(job.runOnce()).isEqualTo(new FilePurgeJob.Result(0, 1, 0, 0));
        assertThat(keysOf(a)).containsExactly(key(a, stays));
        assertThat(row(gone)).containsEntry("status", "PURGED").containsEntry("remove_reason", "DETACHED");
        assertThat(row(gone).get("purged_at")).isNotNull();
        var versions = TestStorage.client().listObjectVersions(r -> r.bucket(TestStorage.BUCKET).prefix(key(a, gone)));
        assertThat(versions.versions()).isEmpty();
        assertThat(versions.deleteMarkers()).isEmpty();
        assertThat(read(a, owner, stays).bytes()).isNotEmpty();
        assertThat(job.runOnce()).isEqualTo(new FilePurgeJob.Result(0, 0, 0, 0));
    }

    /** AC-2.13: nobody saved the form. After 12 hours the upload goes in one run; a younger one is left alone. */
    @Test
    void anAbandonedUploadGoesAfterTwelveHours() {
        LoggedIn a = treasurer();
        UUID old = pdf(a);
        UUID young = pdf(a);
        age(old, "12 hours 2 minutes");
        age(young, "11 hours 50 minutes");
        assertThat(job.runOnce()).isEqualTo(new FilePurgeJob.Result(1, 1, 0, 0));
        assertThat(row(old)).containsEntry("status", "PURGED").containsEntry("remove_reason", "EXPIRED");
        assertThat(status(young)).isEqualTo("PENDING");
        assertThat(keysOf(a)).containsExactly(key(a, young));
    }

    @Test
    void whileTheStorageIsDownTheFileStaysOnTheListAndTheNextRunDeletesIt() {
        LoggedIn a = treasurer();
        UUID id = removed(a);
        store.failOn(Call.DELETE);
        assertThat(job.runOnce()).isEqualTo(new FilePurgeJob.Result(0, 0, 1, 0));
        assertThat(row(id)).containsEntry("status", "REMOVED").containsEntry("purge_attempts", 1);
        store.repair();
        assertThat(job.runOnce().purged()).isEqualTo(1);
        assertThat(status(id)).isEqualTo("PURGED");
        assertThat(keysOf(a)).isEmpty();
    }

    /** "Deleted" is believed only when the object is not there any more, and not when the question fails. */
    @Test
    void theRowIsNotPurgedWithoutProof() {
        LoggedIn a = treasurer();
        UUID id = removed(a);
        store.deleteDoesNothing();
        assertThat(job.runOnce().failed()).isEqualTo(1);
        store.repair();
        store.failOn(Call.EXISTS);
        assertThat(job.runOnce().failed()).isEqualTo(1);
        assertThat(row(id)).containsEntry("status", "REMOVED").containsEntry("purge_attempts", 2);
    }

    /** The bytes of a lost answer (see FileStorageFaultIT) are found and deleted, but not while they may still be on their way. */
    @Test
    void aFailedUploadIsCleanedAfterAMinute() {
        LoggedIn a = treasurer();
        store.loseAnswerOfPut();
        refused(ErrorCode.FILE_STORAGE_UNAVAILABLE, () -> pdf(a));
        store.repair();
        assertThat(job.runOnce()).isEqualTo(new FilePurgeJob.Result(0, 0, 0, 0));
        assertThat(keysOf(a)).hasSize(1);
        db.update("update stored_file set removed_at = now() - interval '2 minutes' where society_id = ?", a.society().getId());
        assertThat(job.runOnce().purged()).isEqualTo(1);
        assertThat(keysOf(a)).isEmpty();
    }

    @Test
    void oneSocietyWithAProblemDoesNotStopTheOthers() {
        LoggedIn a = treasurer();
        LoggedIn b = treasurer();
        LoggedIn c = treasurer();
        UUID ofA = removed(a);
        UUID ofB = removed(b);
        UUID ofC = removed(c);
        store.failForKeysWith(b.society().getId().toString());
        assertThat(job.runOnce()).isEqualTo(new FilePurgeJob.Result(0, 2, 1, 0));
        assertThat(List.of(status(ofA), status(ofB), status(ofC))).containsExactly("PURGED", "REMOVED", "PURGED");
    }

    /** A storage that is down costs a few calls, not one time limit per file; abandoned uploads are still taken off. */
    @Test
    void aStorageThatIsDownIsLeftAloneAfterFiveFailures() {
        LoggedIn a = treasurer();
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            ids.add(removed(a));
        }
        LoggedIn b = treasurer();
        UUID abandoned = pdf(b);
        age(abandoned, "13 hours");
        store.repair();
        store.failOn(Call.values());
        FilePurgeJob.Result r = job.runOnce();
        assertThat(r.failed()).isEqualTo(5);
        assertThat(r.expired()).isEqualTo(1);
        assertThat(store.calls()).isEqualTo(5);
        assertThat(status(abandoned)).isEqualTo("REMOVED");
        store.repair();
        assertThat(job.runOnce().purged()).isEqualTo(9);
        assertThat(ids).allMatch(id -> status(id).equals("PURGED"));
    }

    /** "Within 24 hours" is about to be missed: one ERROR line with a number, no id of a person and no key. */
    @Test
    void anOverdueFileIsAnErrorLine(CapturedOutput out) {
        LoggedIn a = treasurer();
        UUID id = removed(a);
        store.failOn(Call.DELETE);
        db.update("update stored_file set removed_at = now() - interval '22 hours 50 minutes' where id = ?", id);
        assertThat(job.runOnce().overdue()).isZero();
        db.update("update stored_file set removed_at = now() - interval '23 hours 10 minutes' where id = ?", id);
        assertThat(job.runOnce().overdue()).isEqualTo(1);
        assertThat(out.getOut().lines().filter(l -> l.contains("ERROR") && l.contains("File purge"))).singleElement()
                .matches(l -> l.contains("1 removed files are still in the storage"));
        assertThat(out).doesNotContain("files/" + a.society().getId());
    }

    /** In tests the schedule is off; the methods the scheduler calls then do nothing. */
    @Test
    void theScheduleCanBeSwitchedOff() {
        UUID id = removed(treasurer());
        job.everyHour();
        job.afterStart();
        assertThat(status(id)).isEqualTo("REMOVED");
    }
}
