package com.hsp.common.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.FaultyObjectStore;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPhotos;
import com.hsp.common.testsupport.TestStorage;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** What the tests of the file store share: they play the feature that owns the files. */
public abstract class FileStorageSupport extends AbstractIntegrationTest {

    protected static final FilePolicy BILLS = FilePolicy.of("EXPENSE_BILL").kinds(FileKind.JPEG, FileKind.PNG, FileKind.PDF).build();

    @Autowired protected TestLogin login;
    @Autowired protected FileStorageService storage;
    @Autowired protected FaultyObjectStore store;
    @Autowired protected TransactionTemplate tx;
    protected final JdbcTemplate db = OwnerJdbc.template();

    @AfterEach
    void repairTheStore() {
        store.repair();
    }

    protected LoggedIn treasurer() {
        return login.active(Set.of(Role.TREASURER));
    }

    protected static CurrentUser user(LoggedIn who) {
        return new CurrentUser(who.person().getId(), who.member().getId(), who.society().getId(), who.sessionId(), Set.of());
    }

    protected static OwnerRef expense() {
        return OwnerRef.of("EXPENSE", UUID.randomUUID());
    }

    protected StoredFileInfo upload(LoggedIn who, byte[] bytes) {
        return SocietyContext.runAs(who.society().getId(), () -> storage.upload(BILLS, user(who), bytes));
    }

    protected UUID pdf(LoggedIn who) {
        return upload(who, TestPhotos.pdf(UUID.randomUUID().toString())).id();
    }

    /** As a save of the feature does it: inside its transaction. */
    protected AttachResult attach(LoggedIn who, OwnerRef owner, UUID... ids) {
        return SocietyContext.runAs(who.society().getId(), () -> tx.execute(s -> storage.attach(BILLS, owner, List.of(ids), who.member().getId())));
    }

    protected FileContent read(LoggedIn who, OwnerRef owner, UUID id) {
        return SocietyContext.runAs(who.society().getId(), () -> storage.read(owner, id));
    }

    protected List<StoredFileInfo> filesOf(LoggedIn who, OwnerRef owner) {
        return SocietyContext.runAs(who.society().getId(), () -> storage.filesOf(owner));
    }

    protected Map<String, Object> row(UUID id) {
        return db.queryForMap("select * from stored_file where id = ?", id);
    }

    protected String status(UUID id) {
        return (String) row(id).get("status");
    }

    protected static List<String> keysOf(LoggedIn who) {
        return TestStorage.keys("files/" + who.society().getId() + "/");
    }

    protected static String key(LoggedIn who, UUID id) {
        return "files/" + who.society().getId() + "/EXPENSE_BILL/" + id;
    }

    /** The file was uploaded this long ago (e.g. "13 hours"). */
    protected void age(UUID id, String interval) {
        assertThat(db.update("update stored_file set created_at = now() - ?::interval where id = ?", interval, id)).isEqualTo(1);
    }

    protected static HspException refused(ErrorCode code, ThrowingCallable call) {
        HspException[] caught = new HspException[1];
        assertThatThrownBy(call).isInstanceOfSatisfying(HspException.class, e -> {
            assertThat(e.code()).isEqualTo(code);
            caught[0] = e;
        });
        return caught[0];
    }
}
