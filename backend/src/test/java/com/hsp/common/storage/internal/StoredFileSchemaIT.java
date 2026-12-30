package com.hsp.common.storage.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

/** F-007 T-A1: the table {@code stored_file} as the database keeps it (AC-2.5, AC-2.10, AC-9.1) and the narrow function of the job. */
class StoredFileSchemaIT extends AbstractIntegrationTest {

    @Autowired TestLogin login;
    @Autowired StoredFileStore store;
    final JdbcTemplate owner = OwnerJdbc.template();

    /** AC-2.5: the name the user gave is stored nowhere. This list is the whole table; a new column is a decision, not an accident. */
    @Test
    void noNameColumn() {
        List<String> columns = owner.queryForList("select column_name from information_schema.columns where table_schema = 'public' and table_name = 'stored_file'", String.class);
        assertThat(columns).containsExactlyInAnyOrder("id", "society_id", "created_at", "created_by", "updated_at", "updated_by", "deleted_at", "deleted_by", "version",
                "purpose", "kind", "size_bytes", "sha256", "width", "height", "status", "uploaded_by_member_id", "stored_at", "owner_type", "owner_id", "position",
                "attached_at", "removed_at", "remove_reason", "purged_at", "purge_attempts", "scan_result", "scanned_at");
    }

    private UUID pending(LoggedIn who) {
        UUID id = UUID.randomUUID();
        owner.update("insert into stored_file (id, society_id, created_at, created_by, updated_at, updated_by, purpose, kind, size_bytes, sha256, status, uploaded_by_member_id, scan_result, scanned_at) "
                + "values (?, ?, now(), 'test', now(), 'test', 'EXPENSE_BILL', 'PDF', 10, repeat('a', 64), 'PENDING', ?, 'CLEAN', now())", id, who.society().getId(), who.member().getId());
        return id;
    }

    private void refused(String constraint, String set, UUID id) {
        assertThatThrownBy(() -> owner.update("update stored_file set " + set + " where id = ?", id)).as(set)
                .isInstanceOf(DataAccessException.class).hasMessageContaining(constraint);
    }

    /** The shape of each status is kept by the database too, so no code path can leave a half-attached or half-deleted file. */
    @Test
    void theDatabaseRefusesWrongShapes() {
        LoggedIn a = login.active(Set.of(Role.TREASURER));
        UUID id = pending(a);
        refused("ck_stored_file_not_soft_deleted", "deleted_at = now(), deleted_by = 'x'", id);
        refused("ck_stored_file_shape", "status = 'ATTACHED', owner_type = 'EXPENSE', owner_id = gen_random_uuid(), position = 1, attached_at = now()", id);
        refused("ck_stored_file_shape", "status = 'ATTACHED', stored_at = now(), owner_type = 'EXPENSE', owner_id = gen_random_uuid(), attached_at = now()", id);
        refused("ck_stored_file_shape", "status = 'REMOVED'", id);
        refused("ck_stored_file_shape", "status = 'PURGED', purged_at = now()", id);
        refused("ck_stored_file_kind", "kind = 'GIF'", id);
        refused("ck_stored_file_picture", "kind = 'JPEG'", id);
        refused("ck_stored_file_picture", "kind = 'JPEG', width = 10", id);
        refused("ck_stored_file_size", "size_bytes = 0", id);
        refused("ck_stored_file_size", "size_bytes = 10485761", id);
        refused("ck_stored_file_hash", "sha256 = repeat('Z', 64)", id);
        assertThat(owner.update("update stored_file set status = 'REMOVED', removed_at = now(), remove_reason = 'EXPIRED' where id = ?", id)).isEqualTo(1);
    }

    /** AC-B065.6: the second guard behind the application: from V39 on no PDF without a clean check, for the owner of the table neither. */
    @Test
    void theDatabaseTakesNoPdfWithoutACleanCheck() {
        LoggedIn a = login.active(Set.of(Role.TREASURER));
        UUID id = pending(a);
        refused("ck_stored_file_pdf_scanned", "scan_result = null, scanned_at = null", id);
        refused("ck_stored_file_pdf_scanned", "scan_result = null", id); // both checks refuse it, this one is named
        refused("ck_stored_file_scan_result", "scanned_at = null", id);
        refused("ck_stored_file_scan_result", "scan_result = 'INFECTED'", id);
        refused("ck_stored_file_scan_result", "kind = 'JPEG', width = 5, height = 5", id);
        assertThatThrownBy(() -> owner.update("""
                insert into stored_file (id, society_id, created_at, created_by, updated_at, updated_by, purpose, kind, size_bytes, sha256, status, uploaded_by_member_id)
                select gen_random_uuid(), society_id, now(), 'test', now(), 'test', purpose, kind, size_bytes, sha256, status, uploaded_by_member_id from stored_file where id = ?""", id))
                .hasMessageContaining("ck_stored_file_pdf_scanned");
    }

    /** AC-9.3: one file per place of an owner, also when two saves get past every check of the code. */
    @Test
    void onePlaceHoldsOneFile() {
        LoggedIn a = login.active(Set.of(Role.TREASURER));
        UUID expense = UUID.randomUUID();
        String attach = "update stored_file set status = 'ATTACHED', stored_at = now(), owner_type = 'EXPENSE', owner_id = ?, position = 1, attached_at = now() where id = ?";
        owner.update(attach, expense, pending(a));
        UUID second = pending(a);
        assertThatThrownBy(() -> owner.update(attach, expense, second)).hasMessageContaining("ux_stored_file_owner_position");
    }

    /** ADR-012 X-10: the job learns which societies have work, nothing else. */
    @Test
    void theNarrowFunctionNamesOnlySocietiesWithWork() {
        LoggedIn removed = login.active(Set.of(Role.TREASURER));
        LoggedIn abandoned = login.active(Set.of(Role.TREASURER));
        LoggedIn fresh = login.active(Set.of(Role.TREASURER));
        owner.update("update stored_file set status = 'REMOVED', removed_at = now(), remove_reason = 'DISCARDED' where id = ?", pending(removed));
        owner.update("update stored_file set created_at = now() - interval '13 hours' where id = ?", pending(abandoned));
        pending(fresh);
        assertThat(store.societiesWithWork(Instant.now().minus(Duration.ofHours(12))))
                .contains(removed.society().getId(), abandoned.society().getId()).doesNotContain(fresh.society().getId());
    }

    @ParameterizedTest
    @CsvSource({"PT0S", "PT59M"})
    void theNarrowFunctionRefusesATimeThatIsTooClose(Duration ago) {
        assertThatThrownBy(() -> store.societiesWithWork(Instant.now().minus(ago))).isInstanceOf(DataAccessException.class)
                .hasStackTraceContaining("at least one hour ago");
    }
}
