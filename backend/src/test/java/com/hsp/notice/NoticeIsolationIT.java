package com.hsp.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** F-008 AC-10.7: one society never sees or touches the notices and receipts of another, through the API and as the database role. */
class NoticeIsolationIT extends NoticeApiSupport {

    @Autowired JdbcTemplate appJdbc;
    @Autowired TransactionTemplate tx;

    @Test
    void theApiAnswersNotFound() throws Exception {
        LoggedIn a = manager();
        LoggedIn b = manager();
        String id = published(a, "title", "Only in A");
        Map<String, Object> before = row(id);
        refused(open(b, id), 404, "NOT_FOUND");
        refused(open(owner(b, "Ravi Kale"), id), 404, "NOT_FOUND");
        refused(change(b, id, 0), 404, "NOT_FOUND");
        refused(publish(b, id, 0, false), 404, "NOT_FOUND");
        refused(pin(b, id, 0), 404, "NOT_FOUND");
        refused(unpin(b, id, 0), 404, "NOT_FOUND");
        refused(withdraw(b, id, 0, "Wrong date"), 404, "NOT_FOUND");
        refused(remove(b, id, 0), 404, "NOT_FOUND");
        assertThat(row(id)).isEqualTo(before);
        assertThat(receipts(id)).isEmpty();
        for (String path : List.of(API, ALL)) {
            fetch(b, path).andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(0));
            fetch(b, path, "q", "Only").andExpect(jsonPath("$.totalItems").value(0));
        }
        owner(a, "Asha Rao");
        fetch(b, API + "/audience").andExpect(jsonPath("$.recipients").value(1)); // the owner of B, not the one of A
    }

    /** Row-level security: what {@code hsp_app} sees and may do when the code forgets the filter. */
    @Test
    void theAppRoleSeesOnlyTheBoundSociety() throws Exception {
        LoggedIn a = manager();
        LoggedIn b = manager();
        open(a, published(a)).andExpect(status().isOk());
        String ofB = published(b);
        open(b, ofB).andExpect(status().isOk());
        UUID idA = a.society().getId();
        UUID idB = b.society().getId();
        for (String table : new String[] {"notice", "notice_read"}) {
            List<UUID> seen = SocietyContext.runAs(idA, () -> tx.execute(s -> appJdbc.queryForList("select society_id from " + table, UUID.class)));
            assertThat(seen).as(table).containsExactly(idA);
            assertThat(tx.<Long>execute(s -> appJdbc.queryForObject("select count(*) from " + table, Long.class))).as("%s, no society bound", table).isZero();
            int changed = SocietyContext.runAs(idA, () -> tx.execute(s -> appJdbc.update("update " + table + " set updated_by = 'x' where society_id = ?", idB)));
            assertThat(changed).as(table).isZero();
            notAllowed(() -> SocietyContext.runAs(idA, () -> tx.execute(s -> appJdbc.update("update " + table + " set society_id = ?", idB))));
            notAllowed(() -> SocietyContext.runAs(idA, () -> tx.execute(s -> appJdbc.update("delete from " + table))));
        }
        notAllowed(() -> SocietyContext.runAs(idA, () -> tx.execute(s -> appJdbc.update("insert into notice_read (id, society_id, created_at, created_by, updated_at, updated_by, notice_id,"
                + " member_id, first_read_at, last_read_at) values (?, ?, now(), 'test', now(), 'test', ?::uuid, ?, now(), now())", UUID.randomUUID(), idB, ofB, b.member().getId()))));
        assertThat(row(ofB)).containsEntry("society_id", idB);
    }

    private static void notAllowed(org.assertj.core.api.ThrowableAssert.ThrowingCallable body) {
        assertThatThrownBy(body).isInstanceOf(DataAccessException.class).satisfies(e -> {
            Throwable t = e;
            while (t.getCause() != null) {
                t = t.getCause();
            }
            assertThat(((SQLException) t).getSQLState()).isEqualTo("42501");
        });
    }
}
