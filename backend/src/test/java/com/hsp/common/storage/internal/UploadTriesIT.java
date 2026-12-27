package com.hsp.common.storage.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.security.Role;
import com.hsp.common.storage.FileKind;
import com.hsp.common.storage.FilePolicy;
import com.hsp.common.storage.FileStorageService;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.FaultyObjectStore.Call;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPhotos;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** B-063, F-009 AC-1.1, AC-1.2 (F-008/SEC-1): "60 an hour" counts tries, before anything looks at the file. */
@ExtendWith(OutputCaptureExtension.class)
class UploadTriesIT extends UploadTriesSupport {

    private static final Duration SHORT = Duration.ofMillis(1);

    @AfterEach
    void realTime() {
        clock.reset();
    }

    /** The test the backlog asks for. The pictures are refused for their 1,000 scans: after 5 that end at the time limit there is a limit of its own ({@code HeavyPictureLimitIT}). */
    @Test
    void the61stTryAfter60RefusedPicturesNeverReachesTheDecoder() {
        LoggedIn a = treasurer();
        CountingCheck check = countingCheck(SHORT);
        FileStorageService server = server(check, new UploadTurns());
        byte[] tooManyScans = TestPhotos.manyScans(1000);
        for (int i = 0; i < 60; i++) {
            assertThat(refused(ErrorCode.FILE_REFUSED, () -> upload(server, a, BILLS, tooManyScans)).properties()).containsEntry("reason", "UNREADABLE");
        }
        assertThat(check.calls).hasValue(60);
        Instant start = Instant.now();
        HspException e = refused(ErrorCode.RATE_LIMITED, () -> upload(server, a, BILLS, tooManyScans));
        assertThat(Duration.between(start, Instant.now())).isLessThan(Duration.ofSeconds(1));
        assertThat((Long) e.properties().get("retryAfterSeconds")).isBetween(3_000L, 3_601L);
        assertThat(check.calls).hasValue(60);
        // a good file does not help either, and the 429 is not counted (AC-1.2)
        refused(ErrorCode.RATE_LIMITED, () -> upload(server, a, BILLS, TestPhotos.pdf("good")));
        assertThat(check.calls).hasValue(60);
        assertThat(counted(a)).isEqualTo(60);
        assertThat(store.calls()).isZero();
        // a colleague has his own count
        upload(server, login.active(a.society(), Set.of(Role.TREASURER)), BILLS, TestPhotos.pdf("other"));
    }

    @Test
    void everyTryCountsOnceWhateverBecomesOfIt() {
        LoggedIn a = treasurer();
        FileStorageService server = server(countingCheck(SHORT), new UploadTurns());
        List<Runnable> refusals = List.of(
                () -> refused(ErrorCode.FILE_REFUSED, () -> upload(server, a, BILLS, null)),
                () -> refused(ErrorCode.FILE_REFUSED, () -> upload(server, a, BILLS, new byte[0])),
                () -> refused(ErrorCode.FILE_TOO_LARGE, () -> upload(server, a, BILLS, new byte[BILLS.maxBytes() + 1])),
                () -> refused(ErrorCode.FILE_REFUSED, () -> upload(server, a, BILLS, "<html>".getBytes(StandardCharsets.US_ASCII))),
                () -> refused(ErrorCode.FILE_REFUSED, () -> upload(server, a, BILLS, TestPhotos.manyScans(1000))),
                () -> refused(ErrorCode.FILE_REFUSED, () -> upload(server, a, BILLS, TestPhotos.fullDetailHuge())),
                () -> upload(server, a, BILLS, TestPhotos.pdf("stored")),
                () -> {
                    store.failOn(Call.PUT);
                    refused(ErrorCode.FILE_STORAGE_UNAVAILABLE, () -> upload(server, a, BILLS, TestPhotos.pdf("not stored")));
                    store.repair();
                });
        int n = 0;
        for (Runnable r : refusals) {
            r.run();
            assertThat(counted(a)).isEqualTo(++n);
        }
    }

    /** The limit of 20 unattached files stays, and a try that meets it counts (design R-2). */
    @Test
    void theLimitOf20UnattachedFilesStaysAndSuchATryCounts() {
        LoggedIn a = treasurer();
        for (int i = 0; i < 20; i++) {
            pdf(a);
        }
        assertThat(refused(ErrorCode.FILE_LIMIT_REACHED, () -> pdf(a)).properties()).containsEntry("max", 20);
        assertThat(counted(a)).isEqualTo(21);
    }

    /** AC-1.2: four purposes, as four features would have them, and one count. */
    @Test
    void allPurposesShareOneCount() {
        LoggedIn a = treasurer();
        FileStorageService server = server(countingCheck(SHORT), new UploadTurns());
        List<FilePolicy> policies = java.util.stream.Stream.of("EXPENSE_BILL", "NOTICE_FILE", "COMPLAINT_PHOTO", "DOCUMENT")
                .map(p -> FilePolicy.of(p).kinds(FileKind.PDF).build()).toList();
        for (int i = 0; i < 60; i++) {
            FilePolicy policy = policies.get(i % 4);
            refused(ErrorCode.FILE_REFUSED, () -> upload(server, a, policy, new byte[] {1}));
        }
        for (FilePolicy policy : policies) {
            refused(ErrorCode.RATE_LIMITED, () -> upload(server, a, policy, TestPhotos.pdf("x")));
        }
        assertThat(counted(a)).isEqualTo(60);
    }

    /** 503 is counted: whoever keeps the server busy is limited too. */
    @Test
    void aTryThatMeetsABusyServerCounts() throws Exception {
        LoggedIn a = treasurer();
        UploadTurns turns = new UploadTurns(Duration.ofMillis(50));
        CountingCheck check = countingCheck(SHORT);
        FileStorageService server = server(check, turns);
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch end = new CountDownLatch(1);
        Thread other = new Thread(() -> turns.oneAtATime(a.member().getId(), () -> {
            started.countDown();
            try {
                return end.await(1, java.util.concurrent.TimeUnit.MINUTES);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }));
        other.start();
        started.await();
        refused(ErrorCode.FILE_STORAGE_UNAVAILABLE, () -> upload(server, a, BILLS, TestPhotos.pdf("x")));
        end.countDown();
        other.join();
        assertThat(check.calls).hasValue(0);
        assertThat(counted(a)).isEqualTo(1);
        upload(server, a, BILLS, TestPhotos.pdf("x"));
        assertThat(turns.inUse()).isZero();
    }

    /** Neither an unexpected error nor a rollback later on takes the try back, and the person is not blocked by it. */
    @Test
    void anUnexpectedErrorLaterKeepsTheTryAndBlocksNobody() {
        LoggedIn a = treasurer();
        UploadTurns turns = new UploadTurns();
        FileStorageService broken = server(new FileUploadCheck(null) {
            @Override
            public Checked check(byte[] sent, FilePolicy policy) {
                throw new IllegalStateException("broken by the test");
            }
        }, turns);
        assertThatThrownBy(() -> upload(broken, a, BILLS, TestPhotos.pdf("x"))).hasMessage("broken by the test");
        // the row of the file is rolled back: the database refuses a file of 0 bytes
        FileStorageService refusedByTheDatabase = server(new FileUploadCheck(null) {
            @Override
            public Checked check(byte[] sent, FilePolicy policy) {
                return new Checked(FileKind.PDF, new byte[0], "x", null, null);
            }
        }, turns);
        assertThatThrownBy(() -> upload(refusedByTheDatabase, a, BILLS, TestPhotos.pdf("x"))).isInstanceOf(RuntimeException.class);
        assertThat(counted(a)).isEqualTo(2);
        assertThat(turns.inUse()).isZero();
        upload(server(countingCheck(SHORT), turns), a, BILLS, TestPhotos.pdf("x"));
    }

    /** "In any 60 minutes": each try gives its place back when it is an hour old, not at the full hour. */
    @Test
    void theHourSlides() {
        LoggedIn a = treasurer();
        for (int i = 0; i < 30; i++) {
            take(a);
        }
        clock.advance(Duration.ofMinutes(50));
        for (int i = 0; i < 30; i++) {
            take(a);
        }
        assertThat((Long) refused(ErrorCode.RATE_LIMITED, () -> take(a)).properties().get("retryAfterSeconds")).isBetween(500L, 601L);
        clock.advance(Duration.ofMinutes(11));
        for (int i = 0; i < 30; i++) {
            take(a);
        }
        refused(ErrorCode.RATE_LIMITED, () -> take(a));
        clock.advance(Duration.ofMinutes(61));
        take(a);
    }

    @Test
    void thePurgeKeeps24HoursOfEverySociety() {
        List<UUID> old = new ArrayList<>();
        List<UUID> young = new ArrayList<>();
        for (LoggedIn who : List.of(treasurer(), treasurer())) {
            old.add(attempt(who, "24 hours 1 minute"));
            young.add(attempt(who, "23 hours 59 minutes"));
        }
        assertThat(tries.purge()).isGreaterThanOrEqualTo(2);
        assertThat(old).noneMatch(this::exists);
        assertThat(young).allMatch(this::exists);
    }

    private UUID attempt(LoggedIn who, String age) {
        UUID id = UUID.randomUUID();
        db.update("insert into upload_attempt (id, society_id, member_id, attempted_at) values (?, ?, ?, now() - ?::interval)", id, who.society().getId(), who.member().getId(), age);
        return id;
    }

    private boolean exists(UUID id) {
        return db.queryForObject("select count(*) from upload_attempt where id = ?", Integer.class, id) == 1;
    }

    /** The clean-up of the tries runs with the job of the files and never stands in its way. */
    @Test
    void theJobCleansUpAndSurvivesAFailureOfIt(CapturedOutput out) {
        LoggedIn a = treasurer();
        UUID old = attempt(a, "25 hours");
        StoredFileStore societies = new StoredFileStore(jdbc);
        new FilePurgeJob(societies, files, store, tx, clock, properties, tries, exports, true).runOnce();
        assertThat(exists(old)).isFalse();

        UUID file = pdf(a);
        age(file, "13 hours");
        UploadTries broken = mock(UploadTries.class);
        doThrow(new IllegalStateException("broken by the test")).when(broken).purge();
        new FilePurgeJob(societies, files, store, tx, clock, properties, broken, exports, true).runOnce();
        assertThat(status(file)).isEqualTo("PURGED");
        assertThat(out.getOut().lines().filter(l -> l.contains("ERROR") && l.contains("old upload tries"))).hasSize(1);
    }

    /** A person of another society is never counted and never seen. */
    @Test
    void theCountOfAnotherSocietyIsNotVisible() {
        LoggedIn a = treasurer();
        LoggedIn b = treasurer();
        take(a);
        assertThat(seenBy(b)).isZero();
        assertThat(seenBy(a)).isEqualTo(1);
    }

    private int seenBy(LoggedIn who) {
        return SocietyContext.<Integer>runAs(who.society().getId(), () -> tx.execute(s -> jdbc.sql("select count(*) from upload_attempt").query(Integer.class).single()));
    }
}
