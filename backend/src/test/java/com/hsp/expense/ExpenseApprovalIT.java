package com.hsp.expense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** F-007 US-6 through the endpoints E6 and E7, first BR-4: nobody decides on what he sent. */
class ExpenseApprovalIT extends ExpenseApiSupport {

    private LoggedIn sender;
    private LoggedIn admin;

    /** Approval is On; "Asha Patil" (Treasurer) sends, "Ravi Kale" (Society Admin) decides. */
    @BeforeEach
    void twoPeople() {
        sender = colleague(treasurer(), "Asha Patil", Role.TREASURER);
        admin = colleague(sender, "Ravi Kale", Role.SOCIETY_ADMIN);
        approval(sender, true);
    }

    private ResultActions details(LoggedIn who, String id) throws Exception {
        return fetch(who, API + "/" + id).andExpect(status().isOk());
    }

    private List<Object> actions() {
        return audit(sender).stream().map(r -> r.get("action")).toList();
    }

    /** AC-6.1: approved by me and when, in the totals of its month, an audit row; the files stay readable (AC-2.11). */
    @Test
    void approve() throws Exception {
        String file = pdf(sender);
        String id = expense(sender, "amount", "18450.75", "fileIds", List.of(file));
        details(admin, id).andExpect(jsonPath("$.allowed.decide").value(true)).andExpect(jsonPath("$.waitingFor").doesNotExist()).andExpect(jsonPath("$.counted").value(false));
        download(admin, id, file).andExpect(status().isOk());
        fetch(admin, API).andExpect(jsonPath("$.countedTotal").value("0.00"));
        approve(admin, id, 0).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("APPROVED")).andExpect(jsonPath("$.counted").value(true)).andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.approvedBy").value("Ravi Kale")).andExpect(jsonPath("$.approvedAt").exists()).andExpect(jsonPath("$.sentBy").value("Asha Patil"))
                .andExpect(jsonPath("$.allowed.decide").value(false)).andExpect(jsonPath("$.allowed.change").value(false)).andExpect(jsonPath("$.allowed.cancel").value(true));
        fetch(admin, API).andExpect(jsonPath("$.countedTotal").value("18450.75"));
        fetch(sender, "/api/v1/expense-summary").andExpect(jsonPath("$.total.amount").value("18450.75")).andExpect(jsonPath("$.waiting.count").value(0));
        download(sender, id, file).andExpect(status().isOk());
        assertThat(row(id)).containsEntry("approved_by_member_id", admin.member().getId());
        assertThat(actions()).containsExactly("EXPENSE_ENTERED", "EXPENSE_APPROVED");
        assertThat(audit(sender).get(1)).containsEntry("target_id", id).containsEntry("detail", null);
        assertThat(audit(sender).get(1).get("actor")).isNotEqualTo(audit(sender).get(0).get("actor"));
    }

    /** AC-6.2, BR-4, E-16: the Sender is refused through both endpoints, whatever roles he has or gets, and nothing changes. */
    @Test
    void ownRefused() throws Exception {
        String id = expense(sender);
        details(sender, id).andExpect(jsonPath("$.allowed.decide").value(false)).andExpect(jsonPath("$.waitingFor").value("OTHERS"));
        Map<String, Object> before = row(id);
        for (String roles : new String[] {"{TREASURER}", "{SOCIETY_ADMIN}", "{SOCIETY_ADMIN,TREASURER}", "{SOCIETY_ADMIN,TREASURER,COMMITTEE_MEMBER,OWNER}"}) {
            db.update("update society_member set roles = ?::text[] where id = ?", roles, sender.member().getId());
            refused(approve(sender, id, 0), 409, "EXPENSE_OWN_APPROVAL").andExpect(jsonPath("$.detail").value("You sent this expense for approval. Another Admin or Treasurer must approve or reject it."));
            refused(reject(sender, id, 0, "I do not like it"), 409, "EXPENSE_OWN_APPROVAL");
        }
        assertThat(row(id)).isEqualTo(before);
        assertThat(actions()).containsExactly("EXPENSE_ENTERED");
    }

    /** BR-4: the Sender is who saved last, not who entered: the person who changed a Recorded expense cannot approve his change, the first one can. */
    @Test
    void theOneWhoChangedItIsTheSender() throws Exception {
        approval(sender, false);
        String id = expense(sender, "amount", "100.00");
        approval(sender, true);
        change(admin, id, 0, "amount", "900.00").andExpect(status().isOk()).andExpect(jsonPath("$.waitingFor").value("OTHERS")).andExpect(jsonPath("$.sentBy").value("Ravi Kale"));
        refused(approve(admin, id, 1), 409, "EXPENSE_OWN_APPROVAL");
        refused(reject(admin, id, 1, "wrong amount"), 409, "EXPENSE_OWN_APPROVAL");
        approve(sender, id, 1).andExpect(status().isOk()).andExpect(jsonPath("$.approvedBy").value("Asha Patil"));
    }

    /** AC-6.3, E-4: out of the totals, the Sender reads the reason, corrects, and it waits again; the rejection stays in the history. */
    @Test
    void reject() throws Exception {
        String id = expense(sender, "amount", "500.00");
        reject(admin, id, 0, "  The bill is missing \u0928 ").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REJECTED")).andExpect(jsonPath("$.counted").value(false))
                .andExpect(jsonPath("$.allowed.change").value(false)).andExpect(jsonPath("$.allowed.decide").value(false)).andExpect(jsonPath("$.senderName").value("Asha Patil"));
        details(sender, id).andExpect(jsonPath("$.rejectReason").value("The bill is missing \u0928")).andExpect(jsonPath("$.rejectedBy").value("Ravi Kale")).andExpect(jsonPath("$.allowed.change").value(true))
                .andExpect(jsonPath("$.waitingFor").doesNotExist());
        fetch(sender, API).andExpect(jsonPath("$.countedTotal").value("0.00"));
        assertThat(actions()).containsExactly("EXPENSE_ENTERED", "EXPENSE_REJECTED");
        assertThat(JsonPath.<Map<String, Object>>read((String) audit(sender).get(1).get("detail"), "$")).isEqualTo(Map.of("reason", "The bill is missing \u0928"));
        change(sender, id, 1, "amount", "450.00").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("WAITING_APPROVAL")).andExpect(jsonPath("$.rejectedBy").value("Ravi Kale"));
        refused(approve(sender, id, 2), 409, "EXPENSE_OWN_APPROVAL");
        approve(admin, id, 2).andExpect(status().isOk()).andExpect(jsonPath("$.rejectReason").value("The bill is missing \u0928")).andExpect(jsonPath("$.approvedBy").value("Ravi Kale"));
        fetch(sender, API).andExpect(jsonPath("$.countedTotal").value("450.00"));
    }

    /** AC-6.3 on the server too: characters after trimming (the F-006 defect was one character padded with spaces). */
    @ParameterizedTest
    @ValueSource(strings = {"", "    ", "x         ", "         x", "abcd ", "\u3000\u3000\u3000\u3000abcd", "\uD83D\uDE00\uD83D\uDE00\uD83D\uDE00", "bad\u0000reason", "bad\u202Ereason", "two\nlines"})
    void aReasonThatIsNone(String reason) throws Exception {
        String id = expense(sender);
        invalid(reject(admin, id, 0, reason), "reason");
        assertThat(row(id)).containsEntry("status", "WAITING_APPROVAL").containsEntry("version", 0L);
        assertThat(actions()).containsExactly("EXPENSE_ENTERED");
    }

    @Test
    void missingAndLongInputs() throws Exception {
        String id = expense(sender);
        invalid(reject(admin, id, 0, "x".repeat(201)), "reason");
        invalid(send(admin, post(API + "/" + id + "/reject").contentType(MediaType.APPLICATION_JSON).content("{\"version\":0}")), "reason");
        invalid(send(admin, post(API + "/" + id + "/reject").contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"no bill attached\"}")), "version");
        invalid(send(admin, post(API + "/" + id + "/approve").contentType(MediaType.APPLICATION_JSON).content("{}")), "version");
        send(admin, post(API + "/" + id + "/approve").contentType(MediaType.APPLICATION_JSON).content("{\"version\":0,\"x\":\"" + "a".repeat(17 * 1024) + "\"}")).andExpect(status().is(413));
        refused(approve(admin, UUID.randomUUID().toString(), 0), 404, "NOT_FOUND");
        send(null, post(API + "/" + id + "/approve").contentType(MediaType.APPLICATION_JSON).content("{\"version\":0}")).andExpect(status().isUnauthorized());
        reject(admin, id, 0, " " + "\uD83D\uDE00".repeat(200) + " ").andExpect(status().isOk());
    }

    /** AC-6.4: he decides what he saw. */
    @Test
    void staleVersion() throws Exception {
        String id = expense(sender, "amount", "10.00");
        details(admin, id).andExpect(jsonPath("$.version").value(0));
        change(sender, id, 0, "amount", "99999.00").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("WAITING_APPROVAL")).andExpect(jsonPath("$.version").value(1));
        refused(approve(admin, id, 0), 409, "CONCURRENT_MODIFICATION");
        refused(reject(admin, id, 0, "no bill attached"), 409, "CONCURRENT_MODIFICATION");
        refused(approve(admin, id, 7), 409, "CONCURRENT_MODIFICATION");
        assertThat(row(id)).containsEntry("status", "WAITING_APPROVAL").containsEntry("version", 1L);
        approve(admin, id, 1).andExpect(status().isOk()).andExpect(jsonPath("$.amount").value("99999.00"));
    }

    /** AC-6.4: also when only a file changed. */
    @Test
    void aChangedFileIsANewVersion() throws Exception {
        String id = expense(sender, "fileIds", List.of(pdf(sender)));
        change(sender, id, 0, "fileIds", List.of(pdf(sender))).andExpect(status().isOk());
        refused(approve(admin, id, 0), 409, "CONCURRENT_MODIFICATION");
    }

    /** AC-6.6: refused from the next request on; what he approved before stays. */
    @Test
    void deactivatedCaller() throws Exception {
        String approved = expense(sender);
        String open = expense(sender);
        approve(admin, approved, 0).andExpect(status().isOk());
        db.update("update society_member set roles = '{COMMITTEE_MEMBER,OWNER}' where id = ?", admin.member().getId());
        refused(approve(admin, open, 0), 403, "FORBIDDEN");
        refused(reject(admin, open, 0, "no bill attached"), 403, "FORBIDDEN");
        db.update("update society_member set roles = '{SOCIETY_ADMIN}', status = 'DEACTIVATED' where id = ?", admin.member().getId());
        assertThat(approve(admin, open, 0).andReturn().getResponse().getStatus()).isIn(401, 403);
        assertThat(row(open)).containsEntry("status", "WAITING_APPROVAL");
        details(sender, approved).andExpect(jsonPath("$.status").value("APPROVED")).andExpect(jsonPath("$.approvedBy").value("Ravi Kale"));
    }

    /** AC-6.7, 6.5, 4.6: only a waiting expense is decided; the answer says what it is instead. */
    @Test
    void notWaiting() throws Exception {
        approval(sender, false);
        String recorded = expense(sender);
        approval(sender, true);
        String approved = expense(sender);
        approve(admin, approved, 0).andExpect(status().isOk());
        String rejected = expense(sender);
        reject(admin, rejected, 0, "no bill attached").andExpect(status().isOk());
        String cancelled = expense(sender);
        cancel(admin, cancelled, 0, "typed twice").andExpect(status().isOk());
        Map<String, String> texts = Map.of(recorded, "This expense is not waiting for approval.", approved, "This expense is already approved.", rejected, "This expense is already rejected.", cancelled,
                "This expense is already cancelled.");
        for (var e : texts.entrySet()) {
            Map<String, Object> before = row(e.getKey());
            for (LoggedIn who : List.of(admin, sender)) {
                refused(approve(who, e.getKey(), (long) before.get("version")), 409, "EXPENSE_NOT_WAITING").andExpect(jsonPath("$.detail").value(e.getValue()))
                        .andExpect(jsonPath("$.status").value(409)).andExpect(jsonPath("$.expenseStatus").value(before.get("status")));
                refused(reject(who, e.getKey(), (long) before.get("version"), "no bill attached"), 409, "EXPENSE_NOT_WAITING");
            }
            details(admin, e.getKey()).andExpect(jsonPath("$.allowed.decide").value(false));
            assertThat(row(e.getKey())).isEqualTo(before);
        }
    }

    /** AC-6.9, 4.4: nobody changes what was approved, only a cancel takes it out of the totals; who approved it stays. */
    @Test
    void approvedIsOnlyCancelled() throws Exception {
        String id = expense(sender);
        approve(admin, id, 0).andExpect(status().isOk());
        refused(change(sender, id, 1, "amount", "1.00"), 409, "EXPENSE_APPROVED_LOCKED");
        refused(change(admin, id, 1, "amount", "1.00"), 409, "EXPENSE_APPROVED_LOCKED");
        cancel(sender, id, 1, "wrong amount").andExpect(status().isOk()).andExpect(jsonPath("$.approvedBy").value("Ravi Kale"));
        fetch(admin, API).andExpect(jsonPath("$.countedTotal").value("0.00"));
    }

    /** AC-5.5, E-2, E-3: the switch decides nothing; another person still can, and the Sender's save makes it Recorded. */
    @Test
    void offKeepsWaiting() throws Exception {
        String one = expense(sender);
        String two = expense(sender);
        String three = expense(sender);
        reject(admin, three, 0, "no bill attached").andExpect(status().isOk());
        Long version = JsonPath.<Number>read(fetch(admin, SETTINGS).andReturn().getResponse().getContentAsString(), "$.version").longValue();
        saveSetting(admin, false, version).andExpect(status().isOk());
        details(admin, one).andExpect(jsonPath("$.status").value("WAITING_APPROVAL")).andExpect(jsonPath("$.allowed.decide").value(true));
        details(admin, three).andExpect(jsonPath("$.status").value("REJECTED"));
        approve(admin, one, 0).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("APPROVED"));
        change(sender, two, 0).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RECORDED")).andExpect(jsonPath("$.counted").value(true)).andExpect(jsonPath("$.waitingFor").doesNotExist());
        change(sender, three, 1).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RECORDED")).andExpect(jsonPath("$.rejectedBy").value("Ravi Kale"));
    }

    /** AC-6.8: all months, no filter changes it, never the own ones, never those of another society. */
    @Test
    void waitingForMe() throws Exception {
        LoggedIn other = colleague(treasurer(), "Other Society", Role.TREASURER);
        approval(other, true);
        expense(other);
        expense(sender);
        expense(sender, "expenseDate", today().minusDays(300).toString());
        String gone = expense(sender);
        cancel(sender, gone, 0, "typed twice").andExpect(status().isOk());
        String own = expense(admin);
        fetch(admin, API + "?month=" + today().toString().substring(0, 7) + "&category=WATER&status=CANCELLED&search=zz").andExpect(jsonPath("$.waitingForMe").value(2)).andExpect(jsonPath("$.totalItems").value(0));
        fetch(sender, API).andExpect(jsonPath("$.waitingForMe").value(1));
        approve(sender, own, 0).andExpect(status().isOk());
        fetch(sender, API).andExpect(jsonPath("$.waitingForMe").value(0));
        fetch(admin, API + "?status=WAITING_APPROVAL").andExpect(jsonPath("$.totalItems").value(2)).andExpect(jsonPath("$.waitingForMe").value(2));
    }
}
