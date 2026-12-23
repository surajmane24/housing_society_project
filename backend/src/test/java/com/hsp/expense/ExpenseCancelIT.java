package com.hsp.expense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** F-007 AC-4.5, AC-4.6 (E5). */
class ExpenseCancelIT extends ExpenseApiSupport {

    /** Any Admin or Treasurer, from every other status, also what somebody else sent. */
    @Test
    void everyStatusCanBeCancelledByAnyone() throws Exception {
        LoggedIn a = treasurer();
        LoggedIn b = colleague(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        String recorded = expense(a);
        approval(a, true);
        String waiting = expense(a);
        String approved = expense(a);
        decided(approved, "APPROVED", b);
        String rejected = expense(a);
        decided(rejected, "REJECTED", b);
        for (String id : new String[] {recorded, waiting, approved, rejected}) {
            long version = (Long) row(id).get("version");
            cancel(b, id, version, "  typed twice ").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED")).andExpect(jsonPath("$.counted").value(false))
                    .andExpect(jsonPath("$.cancelReason").value("typed twice")).andExpect(jsonPath("$.cancelledBy").value("Ravi Kale")).andExpect(jsonPath("$.cancelledAt").isNotEmpty())
                    .andExpect(jsonPath("$.allowed.change").value(false)).andExpect(jsonPath("$.allowed.cancel").value(false)).andExpect(jsonPath("$.senderName").doesNotExist());
        }
        // the decision before the cancel stays in the history
        assertThat(row(approved)).containsEntry("approved_by_member_id", b.member().getId());
        assertThat(row(rejected)).containsEntry("reject_reason", "The bill is missing");
        assertThat(audit(a)).filteredOn(r -> r.get("action").equals("EXPENSE_CANCELLED")).hasSize(4).allSatisfy(r -> assertThat((String) r.get("detail")).contains("typed twice"));
    }

    /** AC-4.6: nothing brings it back. */
    @Test
    void cancelledIsFinal() throws Exception {
        LoggedIn a = treasurer();
        String id = expense(a);
        cancel(a, id, 0, "typed twice").andExpect(status().isOk());
        Map<String, Object> before = row(id);
        refused(change(a, id, 1), 409, "EXPENSE_CANCELLED");
        refused(cancel(a, id, 1, "typed three times"), 409, "EXPENSE_CANCELLED");
        send(a, delete(API + "/" + id)).andExpect(status().is4xxClientError());
        assertThat(row(id)).isEqualTo(before);
        assertThat(audit(a)).hasSize(2);
    }

    /** The server counts after trimming (B-055). */
    @Test
    void theReasonIsRequired() throws Exception {
        LoggedIn a = treasurer();
        String id = expense(a);
        for (String reason : new String[] {"", "     ", "  four   ", "r".repeat(201), "line\nbreak", "a\u202Ebcdef"}) {
            invalid(cancel(a, id, 0, reason), "reason");
        }
        invalid(send(a, post(API + "/" + id + "/cancel").contentType(MediaType.APPLICATION_JSON).content("{\"version\":0}")), "reason");
        invalid(send(a, post(API + "/" + id + "/cancel").contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"typed twice\"}")), "version");
        assertThat(row(id)).containsEntry("status", "RECORDED").containsEntry("version", 0L);
        cancel(a, id, 0, "x".repeat(200)).andExpect(status().isOk());
        refused(cancel(a, UUID.randomUUID().toString(), 0, "typed twice"), 404, "NOT_FOUND");
    }
}
