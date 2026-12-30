package com.hsp.expense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** F-007 US-4: change an expense (E4). The status of every cell of design 5.3 is in {@code ExpenseStatusPolicyTest}; here the whole way. */
class ExpenseChangeIT extends ExpenseApiSupport {

    /** AC-4.1. */
    @Test
    void recordedOff() throws Exception {
        LoggedIn a = treasurer();
        LoggedIn b = colleague(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        String id = expense(a);
        change(b, id, 0, "amount", "13000", "category", "LIFT", "vendor", "Verma Lifts", "description", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECORDED")).andExpect(jsonPath("$.amount").value("13000.00")).andExpect(jsonPath("$.vendor").value("Verma Lifts"))
                .andExpect(jsonPath("$.description").doesNotExist()).andExpect(jsonPath("$.changedBy").value("Ravi Kale")).andExpect(jsonPath("$.changedAt").isNotEmpty())
                .andExpect(jsonPath("$.enteredBy").value("Test Person")).andExpect(jsonPath("$.version").value(1)).andExpect(jsonPath("$.sentBy").doesNotExist());
        assertThat(audit(a)).extracting(r -> r.get("action")).containsExactly("EXPENSE_ENTERED", "EXPENSE_CHANGED");
    }

    /** AC-4.2, trap 1: a correction cannot slip past the approval, whoever makes it. */
    @Test
    void recordedOnWaitsAgain() throws Exception {
        LoggedIn a = treasurer();
        LoggedIn b = colleague(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        String id = expense(a);
        approval(a, true);
        assertThat(row(id)).as("the switch itself changes nothing").containsEntry("status", "RECORDED");
        change(b, id, 0, "amount", "13000").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("WAITING_APPROVAL")).andExpect(jsonPath("$.counted").value(false))
                .andExpect(jsonPath("$.sentBy").value("Ravi Kale")).andExpect(jsonPath("$.senderName").value("Ravi Kale"));
        assertThat(row(id)).containsEntry("sender_member_id", b.member().getId()).containsEntry("submission_no", 1);
        // also when only a file is added, or nothing at all is different
        for (List<String> files : List.of(List.of(pdf(a)), List.<String>of())) {
            approval(a, false);
            String other = expense(a);
            approval(a, true);
            change(a, other, 0, "fileIds", files).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("WAITING_APPROVAL"));
        }
    }

    /** AC-4.3, BR-4. */
    @Test
    void senderOnly() throws Exception {
        LoggedIn a = colleague(treasurer(), "Asha Patil", Role.TREASURER);
        LoggedIn b = colleague(a, "Ravi Kale", Role.SOCIETY_ADMIN, Role.TREASURER);
        approval(a, true);
        String id = expense(a);
        refused(change(b, id, 0, "amount", "1"), 409, "EXPENSE_SENDER_ONLY").andExpect(jsonPath("$.senderName").value("Asha Patil"))
                .andExpect(jsonPath("$.detail").value("Only Asha Patil can change this expense now."));
        assertThat(row(id)).containsEntry("amount", new BigDecimal("12500.00")).containsEntry("version", 0L);
        // a correction by the Sender keeps it waiting and is not a new submission
        change(a, id, 0, "amount", "12000").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("WAITING_APPROVAL"));
        assertThat(row(id)).containsEntry("submission_no", 1).containsEntry("sender_member_id", a.member().getId());
        // the setting is Off again: still only the Sender, and his save makes it Recorded (AC-5.5)
        approval(a, false);
        refused(change(b, id, 1, "amount", "1"), 409, "EXPENSE_SENDER_ONLY");
        change(a, id, 1, "amount", "12000").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RECORDED")).andExpect(jsonPath("$.senderName").doesNotExist());
        change(b, id, 2, "amount", "11000").andExpect(status().isOk());
    }

    /** AC-4.3: the rejection stays in the history. */
    @Test
    void rejectedSentAgain() throws Exception {
        LoggedIn a = treasurer();
        LoggedIn b = colleague(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        approval(a, true);
        String id = expense(a);
        decided(id, "REJECTED", b);
        refused(change(b, id, 1), 409, "EXPENSE_SENDER_ONLY");
        change(a, id, 1, "fileIds", List.of(pdf(a))).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("WAITING_APPROVAL")).andExpect(jsonPath("$.rejectedBy").value("Ravi Kale"))
                .andExpect(jsonPath("$.rejectReason").value("The bill is missing"));
        assertThat(row(id)).containsEntry("submission_no", 2);
        // rejected again, and the Sender saves while the setting is Off
        decided(id, "REJECTED", b);
        approval(a, false);
        change(a, id, 3).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RECORDED")).andExpect(jsonPath("$.rejectedBy").value("Ravi Kale"));
    }

    /** AC-4.4, 2.11, 6.9: neither the Sender nor anybody else, with the setting On or Off; no field and no file. */
    @Test
    void approvedLocked() throws Exception {
        LoggedIn a = treasurer();
        LoggedIn b = colleague(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        approval(a, true);
        String file = pdf(a);
        String id = expense(a, "fileIds", List.of(file));
        decided(id, "APPROVED", b);
        Map<String, Object> before = row(id);
        for (boolean on : new boolean[] {true, false}) {
            approval(a, on);
            for (LoggedIn who : List.of(a, b)) {
                refused(change(who, id, 1, "fileIds", List.of()), 409, "EXPENSE_APPROVED_LOCKED")
                        .andExpect(jsonPath("$.detail").value("An approved expense cannot be changed. Cancel it and enter it again."));
            }
        }
        assertThat(row(id)).isEqualTo(before);
        assertThat(fileStatus(file)).isEqualTo("ATTACHED");
    }

    /** AC-4.7. */
    @Test
    void staleVersionIsRefused() throws Exception {
        LoggedIn a = treasurer();
        String id = expense(a);
        change(a, id, 0, "amount", "1.00").andExpect(status().isOk());
        refused(change(a, id, 0, "amount", "2.00"), 409, "CONCURRENT_MODIFICATION");
        refused(cancel(a, id, 0, "typed twice"), 409, "CONCURRENT_MODIFICATION");
        assertThat(row(id)).containsEntry("amount", new BigDecimal("1.00")).containsEntry("status", "RECORDED");
        invalid(send(a, put(API + "/" + id).contentType(MediaType.APPLICATION_JSON).content(body(form()))), "version");
    }

    /** AC-1.4 to 1.6 hold on every save. */
    @Test
    void theSameRulesAsForANewExpense() throws Exception {
        LoggedIn a = treasurer();
        String file = pdf(a);
        String id = expense(a, "fileIds", List.of(file));
        invalid(change(a, id, 0, "expenseDate", today().minusDays(366).toString(), "category", null, "vendor", " x ", "amount", "0.001", "paymentMode", "CARD", "fileIds", List.of()), "expenseDate",
                "category", "vendor", "amount", "paymentMode");
        invalid(change(a, id, 0, "fileIds", java.util.stream.Stream.generate(UUID::randomUUID).limit(6).toList()), "fileIds");
        refused(change(a, id, 0, "fileIds", List.of(UUID.randomUUID())), 404, "FILE_NOT_FOUND");
        assertThat(row(id)).containsEntry("version", 0L);
        assertThat(fileStatus(file)).isEqualTo("ATTACHED");
        refused(change(a, UUID.randomUUID().toString(), 0), 404, "NOT_FOUND");
    }

    /** AC-4.9: 365 days still, 366 days no more, whatever date the change brings; a cancel is always possible. */
    @Test
    void tooOld() throws Exception {
        LoggedIn a = treasurer();
        String id = expense(a);
        db.update("update expense set expense_date = ? where id = ?::uuid", today().minusDays(365), id);
        change(a, id, 0).andExpect(status().isOk());
        db.update("update expense set expense_date = ? where id = ?::uuid", today().minusDays(366), id);
        refused(change(a, id, 1), 409, "EXPENSE_TOO_OLD");
        cancel(a, id, 1, "older than a year").andExpect(status().isOk()).andExpect(jsonPath("$.allowed.change").value(false)).andExpect(jsonPath("$.allowed.cancel").value(false));
    }

    /** AC-2.10: a file that was taken away is unreadable at once, and the audit row counts it. The files stand in the order of the form (B-069). */
    @Test
    void removedFile() throws Exception {
        LoggedIn a = treasurer();
        String first = pdf(a);
        String second = pdf(a);
        String id = expense(a, "fileIds", List.of(first, second));
        download(a, id, first).andExpect(status().isOk());
        String third = pdf(a);
        String fourth = pdf(a);
        change(a, id, 0, "fileIds", List.of(second, third, fourth)).andExpect(status().isOk()).andExpect(jsonPath("$.files[0].id").value(second)).andExpect(jsonPath("$.files[1].id").value(third))
                .andExpect(jsonPath("$.files[2].id").value(fourth)).andExpect(jsonPath("$.files[2].position").value(3));
        refused(download(a, id, first), 404, "FILE_NOT_FOUND");
        assertThat(db.queryForMap("select status, remove_reason from stored_file where id = ?::uuid", first)).containsEntry("status", "REMOVED").containsEntry("remove_reason", "DETACHED");
        assertThat((String) audit(a).getLast().get("detail")).contains("\"filesAdded\": 2").contains("\"filesRemoved\": 1");
        // it does not come back
        refused(change(a, id, 1, "fileIds", List.of(first)), 404, "FILE_NOT_FOUND");
    }

    /** AC-6.6 for every write: the person lost the role after his request was let in is in {@code ExpenseConcurrencyIT}; here from the next request on. */
    @Test
    void afterLosingTheRoleNothingWorks() throws Exception {
        LoggedIn a = treasurer();
        String id = expense(a);
        db.update("update society_member set status = 'DEACTIVATED' where id = ?", a.member().getId());
        change(a, id, 0).andExpect(status().is4xxClientError());
        assertThat(row(id)).containsEntry("version", 0L);
    }
}
