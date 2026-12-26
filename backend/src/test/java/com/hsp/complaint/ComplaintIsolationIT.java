package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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

/** AC-5.10: one society never sees or touches the complaints of another, through the API and as the role of the application in the database. */
class ComplaintIsolationIT extends ComplaintApiSupport {

    @Autowired JdbcTemplate appJdbc;
    @Autowired TransactionTemplate tx;

    private UUID raised(LoggedIn raiser) throws Exception {
        return UUID.fromString(read(raise(raiser, form(null, "title", "Only here", "photoIds", List.of(photo(raiser)))).andExpect(status().isCreated()), "$.id"));
    }

    @Test
    void theApiAnswersNotFound() throws Exception {
        LoggedIn a = handler();
        LoggedIn b = handler();
        LoggedIn raiserA = owner(a, "Asha Rao");
        LoggedIn raiserB = owner(b, "Ravi Kale");
        UUID id = raised(raiserA);
        UUID comment = entry(raiserA, id, "COMMENT", "RAISER", "text", "Hello?");
        Map<String, Object> before = row(id);
        Map<String, Map<String, Object>> steps = Map.of("assignee", Map.of("stateVersion", 0), "work-given-to", Map.of("stateVersion", 0, "text", "Vikas"), "start", Map.of("stateVersion", 0),
                "resolve", Map.of("stateVersion", 0, "note", "Repaired"), "reopen", Map.of("stateVersion", 0, "reason", "Wrong lift"), "category", Map.of("stateVersion", 0, "category", "OTHER"),
                "entries", Map.of("text", "A note"), "removals", Map.of("target", "ENTRY_TEXT", "targetId", comment, "reason", "It names a neighbour"));
        for (var s : steps.entrySet()) {
            refused(step(b, ALL, id, s.getKey(), UUID.randomUUID(), s.getValue()), 404, "NOT_FOUND");
        }
        Map<String, Map<String, Object>> hisSteps = Map.of("confirm", Map.of("statusVersion", 0), "not-solved", Map.of("statusVersion", 0, "reason", "Still stops"), "withdraw",
                Map.of("statusVersion", 0), "rating", Map.of("stars", 1), "comments", Map.of("text", "Hello?"));
        for (var s : hisSteps.entrySet()) {
            refused(step(raiserB, MINE, id, s.getKey(), UUID.randomUUID(), s.getValue()), 404, "NOT_FOUND");
        }
        String photo = db.queryForObject("select id::text from complaint_photo where complaint_id = ?", String.class, id);
        refused(download(b, ALL, id, photo), 404, "NOT_FOUND");
        refused(download(raiserB, MINE, id, photo), 404, "NOT_FOUND");
        refused(step(b, ALL, id, "removals", UUID.randomUUID(), Map.of("target", "PHOTO", "targetId", photo, "reason", "It names a neighbour")), 404, "NOT_FOUND");
        refused(send(raiserB, delete(MINE + "/" + id + "/photos/" + photo).header("Idempotency-Key", UUID.randomUUID())), 404, "NOT_FOUND");
        refused(fetch(b, ALL + "/" + id), 404, "NOT_FOUND");
        refused(fetch(raiserB, MINE + "/" + id), 404, "NOT_FOUND");
        fetch(b, ALL, "q", "Only here").andExpect(jsonPath("$.totalItems").value(0));
        fetch(b, ALL, "q", "Asha").andExpect(jsonPath("$.totalItems").value(0));
        fetch(b, ALL + "/figures").andExpect(jsonPath("$.open").value(0)).andExpect(jsonPath("$.unassigned").value(0));
        assertThat(ComplaintIsolationIT.<List<String>>read(fetch(b, ALL + "/handlers"), "$[*].memberId")).containsExactly(b.member().getId().toString());
        // a person of A is nobody in B
        UUID ofB = raised(raiserB);
        invalid(act(b, ofB, "assignee", "memberId", a.member().getId()), "memberId");
        // and its photo is nobody's photo there
        refused(download(b, ALL, ofB, photo), 404, "FILE_NOT_FOUND");
        refused(download(raiserB, MINE, ofB, photo), 404, "FILE_NOT_FOUND");
        assertThat(fileStatus(photo)).isEqualTo("ATTACHED");
        assertThat(row(id)).isEqualTo(before);
        assertThat(kinds(id)).containsExactly("RAISED", "COMMENT");
    }

    /** Row-level security: what {@code hsp_app} sees and may do when the code forgets the filter. */
    @Test
    void theAppRoleSeesOnlyTheBoundSociety() throws Exception {
        LoggedIn a = handler();
        LoggedIn b = handler();
        raised(owner(a, "Asha Rao"));
        UUID ofB = raised(owner(b, "Ravi Kale"));
        UUID idA = a.society().getId();
        UUID idB = b.society().getId();
        for (String table : new String[] {"complaint", "complaint_entry", "complaint_counter", "complaint_photo"}) {
            List<UUID> seen = SocietyContext.runAs(idA, () -> tx.execute(s -> appJdbc.queryForList("select distinct society_id from " + table, UUID.class)));
            assertThat(seen).as(table).containsExactly(idA);
            assertThat(tx.<Long>execute(s -> appJdbc.queryForObject("select count(*) from " + table, Long.class))).as("%s, no society bound", table).isZero();
            String column = table.equals("complaint_counter") ? "last_number = 99" : "updated_by = 'x'";
            assertThat(SocietyContext.<Integer>runAs(idA, () -> tx.execute(s -> appJdbc.update("update " + table + " set " + column + " where society_id = ?", idB)))).as(table).isZero();
            notAllowed(() -> SocietyContext.runAs(idA, () -> tx.execute(s -> appJdbc.update("update " + table + " set society_id = ?", idB))));
            notAllowed(() -> SocietyContext.runAs(idA, () -> tx.execute(s -> appJdbc.update("delete from " + table))));
        }
        assertThat(SocietyContext.<Long>runAs(idA, () -> tx.execute(s -> appJdbc.queryForObject("select count(*) from complaint where search_text like '%only%'", Long.class)))).as("the search too").isEqualTo(1);
        assertThat(row(ofB)).containsEntry("society_id", idB).containsEntry("number", 1L);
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
