package com.hsp.common.storage;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestStorage;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import software.amazon.awssdk.core.sync.RequestBody;

/** AC-9.3, AC-9.1 (design 10.1): a file id is worth nothing outside its society, its uploader, its purpose and its record. */
class FileStorageIsolationIT extends FileStorageSupport {

    /** The connection of the application: the role hsp_app, under row-level security. */
    @Autowired JdbcClient app;

    /** One answer for every reason, and nothing is saved. */
    @Test
    void aFileThatIsNotMineIsNotFound() {
        LoggedIn a = treasurer();
        LoggedIn otherSociety = treasurer();
        LoggedIn colleague = login.active(a.society(), Set.of(Role.TREASURER));
        OwnerRef mine = expense();
        UUID kept = pdf(a);
        attach(a, mine, kept);

        UUID ofOtherSociety = pdf(otherSociety);
        UUID ofColleague = pdf(colleague);
        UUID ofAnotherExpense = pdf(a);
        attach(a, expense(), ofAnotherExpense);
        UUID ofAnotherPurpose = pdf(a);
        db.update("update stored_file set purpose = 'NOTICE_FILE' where id = ?", ofAnotherPurpose);
        UUID neverStored = pdf(a);
        db.update("update stored_file set stored_at = null where id = ?", neverStored);

        for (UUID id : List.of(ofOtherSociety, ofColleague, ofAnotherExpense, ofAnotherPurpose, neverStored, UUID.randomUUID())) {
            refused(ErrorCode.FILE_NOT_FOUND, () -> attach(a, mine, id));
            refused(ErrorCode.FILE_NOT_FOUND, () -> read(a, mine, id));
        }
        assertThat(filesOf(a, mine)).extracting(StoredFileInfo::id).containsExactly(kept);
        assertThat(status(ofOtherSociety)).isEqualTo("PENDING");
        assertThat(status(ofColleague)).isEqualTo("PENDING");
    }

    @Test
    void aSavedFileIsReadOnlyThroughItsOwnRecordAndSociety() {
        LoggedIn a = treasurer();
        LoggedIn b = treasurer();
        OwnerRef owner = expense();
        UUID id = pdf(a);
        refused(ErrorCode.FILE_NOT_FOUND, () -> read(a, owner, id)); // not saved yet
        attach(a, owner, id);
        refused(ErrorCode.FILE_NOT_FOUND, () -> read(a, expense(), id));
        refused(ErrorCode.FILE_NOT_FOUND, () -> read(a, OwnerRef.of("NOTICE", owner.id()), id));
        // the same owner id asked from another society
        refused(ErrorCode.FILE_NOT_FOUND, () -> read(b, owner, id));
        assertThat(filesOf(b, owner)).isEmpty();
        assertThat(SocietyContext.runAs(b.society().getId(), () -> storage.countsOf("EXPENSE", List.of(owner.id())))).containsEntry(owner.id(), 0);
        // a colleague may keep the file of another uploader when it already belongs to the record
        LoggedIn colleague = login.active(a.society(), Set.of(Role.TREASURER));
        assertThat(attach(colleague, owner, id)).isEqualTo(new AttachResult(0, 0, 1));
    }

    /** Somebody with access to the bucket puts the file of B under the key of A: it is not the saved file, so it is not sent. */
    @Test
    void anObjectOfAnotherSocietyUnderMyKeyIsNotSent() {
        LoggedIn a = treasurer();
        LoggedIn b = treasurer();
        OwnerRef owner = expense();
        UUID id = pdf(a);
        attach(a, owner, id);
        byte[] foreign = TestStorage.client().getObjectAsBytes(r -> r.bucket(TestStorage.BUCKET).key(key(b, pdf(b)))).asByteArray();
        TestStorage.client().putObject(r -> r.bucket(TestStorage.BUCKET).key(key(a, id)), RequestBody.fromBytes(foreign));
        refused(ErrorCode.FILE_STORAGE_UNAVAILABLE, () -> read(a, owner, id));
    }

    /** The database itself: bound to A, no row of B; bound to nobody, no row at all; and no delete for anybody. */
    @Test
    void theDatabaseShowsOnlyTheRowsOfTheSociety() {
        LoggedIn a = treasurer();
        LoggedIn b = treasurer();
        UUID ofA = pdf(a);
        UUID ofB = pdf(b);
        List<UUID> seen = SocietyContext.runAs(a.society().getId(), () -> tx.execute(s -> app.sql("select id from stored_file").query(UUID.class).list()));
        assertThat(seen).contains(ofA).doesNotContain(ofB);
        assertThat(tx.<List<UUID>>execute(s -> app.sql("select id from stored_file").query(UUID.class).list())).isEmpty();
        int changed = SocietyContext.runAs(a.society().getId(), () -> tx.execute(s -> app.sql("update stored_file set purge_attempts = 9 where id = :id").param("id", ofB).update()));
        assertThat(changed).isZero();
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> SocietyContext.runAs(a.society().getId(),
                () -> tx.execute(s -> app.sql("delete from stored_file where id = :id").param("id", ofA).update()))).hasStackTraceContaining("permission denied");
    }
}
