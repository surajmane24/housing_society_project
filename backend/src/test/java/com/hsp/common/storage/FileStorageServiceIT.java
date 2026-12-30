package com.hsp.common.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.error.ValidationFailedException;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPhotos;
import com.hsp.common.testsupport.TestStorage;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.IllegalTransactionStateException;

/** F-007 T-A4: the file store as a feature uses it, with a real database and a real S3 server. AC-2.2, AC-2.5, AC-2.10, AC-2.13. */
class FileStorageServiceIT extends FileStorageSupport {

    @Test
    void aPhotoIsStoredCleanAndComesBackThroughItsOwner() {
        LoggedIn a = treasurer();
        StoredFileInfo info = upload(a, TestPhotos.phoneJpeg(TestPhotos.picture(300, 200, BufferedImage.TYPE_INT_RGB), 6));
        assertThat(info).extracting(StoredFileInfo::kind, StoredFileInfo::width, StoredFileInfo::height, StoredFileInfo::position)
                .containsExactly(FileKind.JPEG, 200, 300, null);
        assertThat(row(info.id())).containsEntry("status", "PENDING").containsEntry("size_bytes", info.sizeBytes())
                .containsEntry("uploaded_by_member_id", a.member().getId()).containsEntry("society_id", a.society().getId());
        assertThat(row(info.id()).get("stored_at")).isNotNull();

        OwnerRef owner = expense();
        assertThat(attach(a, owner, info.id())).isEqualTo(new AttachResult(1, 0, 0));
        FileContent c = read(a, owner, info.id());
        assertThat(c.contentType()).isEqualTo("image/jpeg");
        assertThat(c.info().position()).isEqualTo(1);
        assertThat(c.bytes()).hasSize(info.sizeBytes());
        assertThat(new String(c.bytes(), StandardCharsets.ISO_8859_1)).doesNotContain(TestPhotos.CAMERA, TestPhotos.GPS, TestPhotos.COMMENT);
        assertThat(c.toString()).isEqualTo("FileContent[" + info.id() + "]");
    }

    /** AC-2.5: the storage knows ids and nothing else. */
    @Test
    void theKeyIsMadeOfIds() {
        LoggedIn a = treasurer();
        UUID id = pdf(a);
        assertThat(keysOf(a)).containsExactly("files/" + a.society().getId() + "/EXPENSE_BILL/" + id);
    }

    @Test
    void aPdfIsStoredAsItCame() {
        LoggedIn a = treasurer();
        byte[] pdf = TestPhotos.pdf("bill of the plumber");
        StoredFileInfo info = upload(a, pdf);
        assertThat(info).isEqualTo(new StoredFileInfo(info.id(), FileKind.PDF, pdf.length, null, null, null));
        OwnerRef owner = expense();
        attach(a, owner, info.id());
        assertThat(read(a, owner, info.id()).bytes()).isEqualTo(pdf);
    }

    /** AC-2.2, AC-2.1: a refused file leaves nothing behind, neither a row nor an object. */
    @Test
    void refusedFilesLeaveNothing() {
        LoggedIn a = treasurer();
        for (var c : List.of(java.util.Map.entry(new byte[0], "EMPTY"), java.util.Map.entry(TestPhotos.gif(5, 5), "TYPE"),
                java.util.Map.entry("<html>".getBytes(StandardCharsets.US_ASCII), "TYPE"),
                java.util.Map.entry(Arrays.copyOf(TestPhotos.png(50, 50), 60), "UNREADABLE"), java.util.Map.entry(TestPhotos.hugePng(20_001, 1), "TOO_MANY_PIXELS"),
                // B-056: what F-007/SEC-1 sent
                java.util.Map.entry(TestPhotos.fullDetailHuge(), "TOO_MANY_PIXELS"), java.util.Map.entry(TestPhotos.manyScans(1000), "UNREADABLE"))) {
            HspException e = refused(ErrorCode.FILE_REFUSED, () -> upload(a, c.getKey()));
            assertThat(e.properties()).containsEntry("reason", c.getValue());
        }
        assertThat(refused(ErrorCode.FILE_REFUSED, () -> upload(a, null)).properties()).containsEntry("reason", "EMPTY");
        refused(ErrorCode.FILE_TOO_LARGE, () -> upload(a, new byte[BILLS.maxBytes() + 1]));
        // a kind that exists but that this feature does not take
        FilePolicy pdfOnly = FilePolicy.of("EXPENSE_BILL").kinds(FileKind.PDF).build();
        refused(ErrorCode.FILE_REFUSED, () -> SocietyContext.runAs(a.society().getId(), () -> storage.upload(pdfOnly, user(a), TestPhotos.png(5, 5))));
        assertThat(db.queryForObject("select count(*) from stored_file where society_id = ?", Integer.class, a.society().getId())).isZero();
        assertThat(keysOf(a)).isEmpty();
        assertThat(store.calls()).isZero();
    }

    /** The limit is about what is stored too: a small PNG file can grow when it is written again. */
    @Test
    void aStoredFileIsNeverOverTheLimit() {
        LoggedIn a = treasurer();
        FilePolicy tiny = FilePolicy.of("EXPENSE_BILL").kinds(FileKind.PNG).maxBytes(3000).build();
        byte[] small = TestPhotos.hugePng(2000, 2000);
        assertThat(small.length).isLessThan(3000);
        refused(ErrorCode.FILE_TOO_LARGE, () -> SocietyContext.runAs(a.society().getId(), () -> storage.upload(tiny, user(a), small)));
        assertThat(keysOf(a)).isEmpty();
    }

    // ---- the files of a record

    @Test
    void aSaveSetsExactlyTheseFilesInThisOrder() {
        LoggedIn a = treasurer();
        OwnerRef owner = expense();
        UUID one = pdf(a);
        UUID two = pdf(a);
        UUID three = pdf(a);
        assertThat(attach(a, owner, one, two, three)).isEqualTo(new AttachResult(3, 0, 0));
        assertThat(attach(a, owner, one, two, three)).isEqualTo(new AttachResult(0, 0, 3)).matches(r -> !r.changed());

        UUID four = pdf(a);
        UUID five = pdf(a);
        assertThat(attach(a, owner, five, three, one, four)).isEqualTo(new AttachResult(2, 1, 2, true));
        assertThat(filesOf(a, owner)).extracting(StoredFileInfo::id).containsExactly(five, three, one, four);
        assertThat(filesOf(a, owner)).extracting(StoredFileInfo::position).containsExactly(1, 2, 3, 4);

        // AC-2.10: the removed file is unreadable from this moment, and its id is worth nothing any more
        assertThat(row(two)).containsEntry("status", "REMOVED").containsEntry("remove_reason", "DETACHED");
        refused(ErrorCode.FILE_NOT_FOUND, () -> read(a, owner, two));
        refused(ErrorCode.FILE_NOT_FOUND, () -> attach(a, owner, one, two));
        refused(ErrorCode.FILE_NOT_FOUND, () -> attach(a, expense(), two));

        assertThat(attach(a, owner)).isEqualTo(new AttachResult(0, 4, 0));
        assertThat(filesOf(a, owner)).isEmpty();
    }

    /** B-069: every order of the files that stay, from every other one: two change places, all move round, the first one goes. Each place holds one file at any moment. */
    @Test
    void everyOrderCanBeSaved() {
        LoggedIn a = treasurer();
        OwnerRef owner = expense();
        List<UUID> f = java.util.stream.Stream.generate(() -> pdf(a)).limit(5).toList();
        attach(a, owner, f.toArray(UUID[]::new));
        for (int[] order : new int[][] {{1, 0, 2, 3, 4}, {4, 3, 2, 1, 0}, {3, 4, 0, 1, 2}, {0, 1, 2, 3, 4}, {1, 2, 3, 4, 0}}) {
            UUID[] ids = java.util.Arrays.stream(order).mapToObj(f::get).toArray(UUID[]::new);
            assertThat(attach(a, owner, ids)).isEqualTo(new AttachResult(0, 0, 5, true)).matches(AttachResult::changed);
            assertThat(filesOf(a, owner)).extracting(StoredFileInfo::id).containsExactly(ids);
            assertThat(filesOf(a, owner)).extracting(StoredFileInfo::position).containsExactly(1, 2, 3, 4, 5);
            assertThat(attach(a, owner, ids)).as("the same again changes nothing").matches(r -> !r.changed());
        }
        UUID added = pdf(a);
        assertThat(attach(a, owner, f.get(3), added, f.get(2))).isEqualTo(new AttachResult(1, 3, 2, true));
        assertThat(filesOf(a, owner)).extracting(StoredFileInfo::id).containsExactly(f.get(3), added, f.get(2));
        assertThat(attach(a, owner, added, f.get(2))).as("only taken away: no other order").isEqualTo(new AttachResult(0, 1, 2));
        assertThat(filesOf(a, owner)).extracting(StoredFileInfo::position).as("the others keep their number").containsExactly(2, 3);
    }

    /** Nothing half-done: a wrong id in the list leaves the record as it was, also the files that were to be removed. */
    @Test
    void oneWrongFileStopsTheWholeSave() {
        LoggedIn a = treasurer();
        OwnerRef owner = expense();
        UUID one = pdf(a);
        attach(a, owner, one);
        UUID two = pdf(a);
        refused(ErrorCode.FILE_NOT_FOUND, () -> attach(a, owner, two, UUID.randomUUID()));
        assertThat(filesOf(a, owner)).extracting(StoredFileInfo::id).containsExactly(one);
        assertThat(status(two)).isEqualTo("PENDING");
    }

    /** The save of the feature fails after the files: the files go back with it. */
    @Test
    void aRollbackOfTheFeatureTakesTheFilesBack() {
        LoggedIn a = treasurer();
        UUID one = pdf(a);
        OwnerRef owner = expense();
        assertThatThrownBy(() -> SocietyContext.runAs(a.society().getId(), () -> tx.execute(s -> {
            storage.attach(BILLS, owner, List.of(one), a.member().getId());
            throw new IllegalStateException("the feature stops");
        }))).hasMessage("the feature stops");
        assertThat(status(one)).isEqualTo("PENDING");
        attach(a, owner, one);
    }

    @Test
    void theListOfFilesIsChecked() {
        LoggedIn a = treasurer();
        UUID one = pdf(a);
        List<List<UUID>> bad = new ArrayList<>(List.of(java.util.stream.Stream.generate(UUID::randomUUID).limit(6).toList(), List.of(one, one)));
        bad.add(Collections.singletonList(null));
        bad.add(Collections.nCopies(40_000, null));
        for (List<UUID> ids : bad) {
            Instant start = Instant.now();
            assertThatThrownBy(() -> SocietyContext.runAs(a.society().getId(), () -> tx.execute(s -> storage.attach(BILLS, expense(), ids, a.member().getId()))))
                    .isInstanceOfSatisfying(ValidationFailedException.class, e -> assertThat(e.violations()).singleElement().matches(v -> v.field().equals("fileIds")));
            assertThat(Duration.between(start, Instant.now())).isLessThan(Duration.ofSeconds(1));
        }
        assertThat(SocietyContext.<AttachResult>runAs(a.society().getId(), () -> tx.execute(s -> storage.attach(BILLS, expense(), null, a.member().getId()))))
                .isEqualTo(new AttachResult(0, 0, 0));
    }

    @Test
    void countsForAListPage() {
        LoggedIn a = treasurer();
        OwnerRef two = expense();
        OwnerRef none = expense();
        attach(a, two, pdf(a), pdf(a));
        assertThat(SocietyContext.runAs(a.society().getId(), () -> storage.countsOf("EXPENSE", List.of(two.id(), none.id(), two.id()))))
                .containsOnly(java.util.Map.entry(two.id(), 2), java.util.Map.entry(none.id(), 0));
        assertThat(SocietyContext.runAs(a.society().getId(), () -> storage.countsOf("NOTICE", List.of(two.id())))).containsEntry(two.id(), 0);
        assertThat(SocietyContext.runAs(a.society().getId(), () -> storage.countsOf("EXPENSE", List.of()))).isEmpty();
    }

    /** F-008 T-19: pictures and PDFs apart, also here only the files that a record has now. */
    @Test
    void countsByKindForAListPage() {
        LoggedIn a = treasurer();
        OwnerRef mixed = expense();
        OwnerRef none = expense();
        UUID gone = pdf(a);
        UUID picture = upload(a, TestPhotos.png(5, 5)).id();
        UUID one = pdf(a);
        UUID two = pdf(a);
        attach(a, mixed, gone, picture, one, two);
        attach(a, mixed, picture, one, two);
        assertThat(SocietyContext.runAs(a.society().getId(), () -> storage.countsByKind("EXPENSE", List.of(mixed.id(), none.id(), mixed.id()))))
                .containsOnly(java.util.Map.entry(mixed.id(), java.util.Map.of(FileKind.PNG, 1, FileKind.PDF, 2)), java.util.Map.entry(none.id(), java.util.Map.of()));
        assertThat(SocietyContext.runAs(a.society().getId(), () -> storage.countsByKind("NOTICE", List.of(mixed.id())))).containsEntry(mixed.id(), java.util.Map.of());
        assertThat(SocietyContext.runAs(a.society().getId(), () -> storage.countsByKind("EXPENSE", List.of()))).isEmpty();
    }

    // ---- taking back

    @Test
    void aFileThatWasNeverSavedCanBeTakenBackOnlyByItsUploader() {
        LoggedIn a = treasurer();
        LoggedIn b = login.active(a.society(), java.util.Set.of(com.hsp.common.security.Role.TREASURER));
        UUID one = pdf(a);
        refused(ErrorCode.FILE_NOT_FOUND, () -> discard(b, one));
        discard(a, one);
        assertThat(row(one)).containsEntry("status", "REMOVED").containsEntry("remove_reason", "DISCARDED");
        refused(ErrorCode.FILE_NOT_FOUND, () -> discard(a, one));
        refused(ErrorCode.FILE_NOT_FOUND, () -> attach(a, expense(), one));
        refused(ErrorCode.FILE_NOT_FOUND, () -> discard(a, UUID.randomUUID()));

        UUID saved = pdf(a);
        OwnerRef owner = expense();
        attach(a, owner, saved);
        refused(ErrorCode.FILE_NOT_FOUND, () -> discard(a, saved));
        assertThat(read(a, owner, saved).bytes()).isNotEmpty();
    }

    private void discard(LoggedIn who, UUID id) {
        SocietyContext.runAs(who.society().getId(), () -> {
            storage.discard(BILLS, user(who), id);
            return null;
        });
    }

    // ---- limits (AC-2.13)

    @Test
    void pendingLimit() {
        LoggedIn a = treasurer();
        List<UUID> waiting = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            waiting.add(pdf(a));
        }
        assertThat(refused(ErrorCode.FILE_LIMIT_REACHED, () -> pdf(a)).properties()).containsEntry("max", 20);
        // a colleague, and another kind of file of the same person, have their own room
        pdf(login.active(a.society(), java.util.Set.of(com.hsp.common.security.Role.TREASURER)));
        FilePolicy notices = FilePolicy.of("NOTICE_FILE").kinds(FileKind.PDF).build();
        SocietyContext.runAs(a.society().getId(), () -> storage.upload(notices, user(a), TestPhotos.pdf("n")));
        // room again: one is saved, one is taken back, one expires
        attach(a, expense(), waiting.get(0));
        pdf(a);
        discard(a, waiting.get(1));
        pdf(a);
        age(waiting.get(2), "12 hours 1 minute");
        pdf(a);
        refused(ErrorCode.FILE_LIMIT_REACHED, () -> pdf(a));
    }

    @Test
    void sixtyUploadsAnHour() {
        LoggedIn a = treasurer();
        pdf(a);
        ageTry(a, "50 minutes");
        for (int i = 1; i < 60; i++) {
            discard(a, pdf(a));
        }
        HspException e = refused(ErrorCode.RATE_LIMITED, () -> pdf(a));
        assertThat((Long) e.properties().get("retryAfterSeconds")).isBetween(500L, 601L);
        ageTry(a, "61 minutes");
        pdf(a);
    }

    /** B-063: the hour counts tries, so the oldest try (and no longer the row of the file) is what gets older. */
    private void ageTry(LoggedIn who, String interval) {
        assertThat(db.update("""
                update upload_attempt set attempted_at = now() - ?::interval
                 where id = (select id from upload_attempt where member_id = ? order by attempted_at limit 1)""", interval, who.member().getId())).isEqualTo(1);
    }

    @Test
    void anExpiredUploadCanNotBeSaved() {
        LoggedIn a = treasurer();
        UUID one = pdf(a);
        age(one, "11 hours 59 minutes");
        UUID two = pdf(a);
        age(two, "12 hours 1 minute");
        refused(ErrorCode.FILE_NOT_FOUND, () -> attach(a, expense(), two));
        attach(a, expense(), one);
    }

    // ---- transactions (trap 4)

    @Test
    void storageIsNeverCalledInsideATransactionAndAttachNeedsOne() {
        LoggedIn a = treasurer();
        UUID one = pdf(a);
        OwnerRef owner = expense();
        attach(a, owner, one);
        assertThatThrownBy(() -> SocietyContext.runAs(a.society().getId(), () -> tx.execute(s -> storage.upload(BILLS, user(a), TestPhotos.pdf("x")))))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("must not run inside a transaction");
        assertThatThrownBy(() -> SocietyContext.runAs(a.society().getId(), () -> tx.execute(s -> storage.read(owner, one))))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("must not run inside a transaction");
        assertThatThrownBy(() -> SocietyContext.runAs(a.society().getId(), () -> storage.attach(BILLS, owner, List.of(), a.member().getId())))
                .isInstanceOf(IllegalTransactionStateException.class);
        assertThat(TestStorage.keys(key(a, one))).hasSize(1);
    }
}
