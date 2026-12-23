package com.hsp.expense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** F-007 AC-9.1 to 9.3: one society never sees or touches the expenses, files and setting of another, through the API and as the database role. */
class ExpenseIsolationIT extends ExpenseApiSupport {

    @Autowired JdbcTemplate appJdbc;
    @Autowired TransactionTemplate tx;

    /** Society B with every role that can do something. */
    private LoggedIn stranger() {
        return login.active(Set.of(Role.SOCIETY_ADMIN, Role.TREASURER));
    }

    @Test
    void theApiAnswersNotFound() throws Exception {
        LoggedIn a = treasurer();
        LoggedIn b = stranger();
        String file = pdf(a);
        String waiting = pdf(a);
        String id = expense(a, "fileIds", List.of(file));
        Map<String, Object> before = row(id);
        refused(fetch(b, API + "/" + id), 404, "NOT_FOUND");
        refused(change(b, id, 0), 404, "NOT_FOUND");
        refused(cancel(b, id, 0, "typed twice"), 404, "NOT_FOUND");
        refused(approve(b, id, 0), 404, "NOT_FOUND");
        refused(reject(b, id, 0, "no bill attached"), 404, "NOT_FOUND");
        refused(download(b, id, file), 404, "NOT_FOUND");
        refused(download(b, expense(b), file), 404, "FILE_NOT_FOUND");
        refused(discard(b, waiting), 404, "FILE_NOT_FOUND");
        refused(create(b, form("fileIds", List.of(waiting))), 404, "FILE_NOT_FOUND");
        assertThat(row(id)).isEqualTo(before);
        assertThat(fileStatus(waiting)).isEqualTo("PENDING");
        assertThat(fileStatus(file)).isEqualTo("ATTACHED");
    }

    @Test
    void listSearchSummaryAndSettingAreThoseOfTheOwnSociety() throws Exception {
        LoggedIn a = treasurer();
        LoggedIn b = stranger();
        approval(b, true);
        expense(a, "vendor", "Only In A");
        fetch(b, API).andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(0)).andExpect(jsonPath("$.countedTotal").value("0.00"));
        fetch(b, API + "?search=Only").andExpect(jsonPath("$.totalItems").value(0));
        fetch(b, "/api/v1/expense-summary").andExpect(jsonPath("$.rows.length()").value(0)).andExpect(jsonPath("$.financialYear.total").value("0.00")).andExpect(jsonPath("$.waiting.count").value(0));
        // the setting of B does not make the expenses of A wait
        create(a, form()).andExpect(jsonPath("$.status").value("RECORDED"));
        create(b, form()).andExpect(jsonPath("$.status").value("WAITING_APPROVAL"));
        fetch(a, API).andExpect(jsonPath("$.totalItems").value(2));
    }

    /** Row-level security: what {@code hsp_app} sees and may do when the code forgets the filter. */
    @Test
    void theAppRoleSeesOnlyTheBoundSociety() throws Exception {
        LoggedIn a = treasurer();
        LoggedIn b = stranger();
        approval(a, true);
        approval(b, true);
        expense(a);
        String ofB = expense(b);
        UUID idA = a.society().getId();
        UUID idB = b.society().getId();
        for (String table : new String[] {"expense", "expense_settings"}) {
            List<UUID> seen = SocietyContext.runAs(idA, () -> tx.execute(s -> appJdbc.queryForList("select society_id from " + table, UUID.class)));
            assertThat(seen).as(table).containsExactly(idA);
            assertThat(tx.<Long>execute(s -> appJdbc.queryForObject("select count(*) from " + table, Long.class))).as("%s, no society bound", table).isZero();
            int changed = SocietyContext.runAs(idA, () -> tx.execute(s -> appJdbc.update("update " + table + " set updated_by = 'x' where society_id = ?", idB)));
            assertThat(changed).as(table).isZero();
            notAllowed(() -> SocietyContext.runAs(idA, () -> tx.execute(s -> appJdbc.update("update " + table + " set society_id = ?", idB))));
            notAllowed(() -> SocietyContext.runAs(idA, () -> tx.execute(s -> appJdbc.update("delete from " + table))));
        }
        notAllowed(() -> SocietyContext.runAs(idA, () -> tx.execute(s -> appJdbc.update("insert into expense_settings (id, society_id, created_at, created_by, updated_at, updated_by)"
                + " values (?, ?, now(), 'test', now(), 'test')", UUID.randomUUID(), idB))));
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
