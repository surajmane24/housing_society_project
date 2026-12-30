package com.hsp.expense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notification.NotificationTestSupport;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** B-060 (AC-B060.1 to .5, D-2): the other Society Admins and Treasurers are told when the approval of expenses is switched, and nobody else. */
class ExpenseApprovalSwitchIT extends ExpenseApiSupport {

    private static final String SWITCHED = "EXPENSE_APPROVAL_SWITCHED";
    private static final String WHEN = "\\d{2}-[A-Z][a-z]{2}-\\d{4} \\d{2}:\\d{2}";

    @Autowired NotificationTestSupport nts;

    private LoggedIn admin;
    private LoggedIn second;
    private LoggedIn treasurer;
    private List<LoggedIn> others;

    @BeforeEach
    void society() {
        // the one who switches is Treasurer too
        admin = colleague(login.active(Set.of(Role.SOCIETY_ADMIN)), "Asha Patil", Role.SOCIETY_ADMIN, Role.TREASURER);
        db.update("update society_member set status = 'DEACTIVATED' where society_id = ? and id <> ?", admin.society().getId(), admin.member().getId());
        second = colleague(admin, "Ravi Kale", Role.SOCIETY_ADMIN);
        treasurer = colleague(admin, "Uma Rao", Role.TREASURER, Role.OWNER);
        LoggedIn gone = colleague(admin, "Gone Person", Role.TREASURER);
        db.update("update society_member set status = 'DEACTIVATED' where id = ?", gone.member().getId());
        others = List.of(gone, colleague(admin, "Mina Member", Role.COMMITTEE_MEMBER), colleague(admin, "Om Owner", Role.OWNER), colleague(admin, "Tara Tenant", Role.TENANT),
                colleague(admin, "Fay Family", Role.FAMILY_MEMBER), colleague(login.active(Set.of(Role.SOCIETY_ADMIN)), "Other Society", Role.SOCIETY_ADMIN, Role.TREASURER));
    }

    private List<Map<String, Object>> told(LoggedIn who) {
        return nts.inboxOf(who.member().getId()).stream().filter(i -> SWITCHED.equals(i.get("type"))).toList();
    }

    private void language(LoggedIn who, String code) {
        db.update("update person set language = ? where id = (select person_id from society_member where id = ?)", code, who.member().getId());
    }

    private void process() {
        nts.process(admin.society().getId());
        nts.process(others.getLast().society().getId());
    }

    private void nobodyElse() {
        for (LoggedIn who : others) {
            assertThat(nts.inboxOf(who.member().getId())).isEmpty();
            assertThat(nts.deliveriesOf(who.member().getId())).isEmpty();
        }
    }

    /** AC-B060.1 to .4: on and off, each once, in the language of the reader; Inbox and push, no e-mail; the one who switched gets nothing. */
    @Test
    void whoIsToldWhat() throws Exception {
        expense(treasurer, "vendor", "Sharma Electricals", "amount", "12500.00");
        language(second, "hi");
        saveSetting(admin, true, null).andExpect(status().isOk());
        process();
        saveSetting(admin, false, 0L).andExpect(status().isOk());
        process();
        process();
        assertThat(told(treasurer)).extracting(i -> i.get("title")).containsExactlyInAnyOrder("Approval of expenses switched on", "Approval of expenses switched off");
        assertThat(told(treasurer)).extracting(i -> (String) i.get("body")).anySatisfy(b -> assertThat(b)
                .matches("Asha Patil switched the approval of expenses on, on " + WHEN + "\\. Every expense now needs a second person\\.")).anySatisfy(b -> assertThat(b)
                .matches("Asha Patil switched the approval of expenses off, on " + WHEN + "\\. Expenses that were waiting can now be saved by their sender without a second person\\."));
        assertThat(told(second)).extracting(i -> i.get("title")).containsExactlyInAnyOrder("खर्च की मंज़ूरी चालू की गई", "खर्च की मंज़ूरी बंद की गई");
        assertThat(told(second)).extracting(i -> (String) i.get("body")).anySatisfy(b -> assertThat(b)
                .matches("Asha Patil ने " + WHEN + " को खर्च की मंज़ूरी चालू की। अब हर खर्च के लिए दूसरे व्यक्ति की ज़रूरत है।"));
        assertThat(told(second).toString() + told(treasurer) + nts.deliveriesOf(second.member().getId())).doesNotContain("Sharma").doesNotContain("12,500").doesNotContain("12500");
        assertThat(nts.deliveriesOf(treasurer.member().getId())).extracting(d -> d.get("channel")).containsOnly("PUSH");
        assertThat(nts.inboxOf(admin.member().getId())).isEmpty();
        assertThat(nts.deliveriesOf(admin.member().getId())).isEmpty();
        nobodyElse();
    }

    @Test
    void inMarathi() throws Exception {
        language(treasurer, "mr");
        saveSetting(admin, true, null).andExpect(status().isOk());
        saveSetting(admin, false, 0L).andExpect(status().isOk());
        process();
        assertThat(told(treasurer)).extracting(i -> i.get("title")).containsExactlyInAnyOrder("खर्चाची मंजुरी सुरू केली", "खर्चाची मंजुरी बंद केली");
        assertThat(told(treasurer)).extracting(i -> (String) i.get("body")).anySatisfy(b -> assertThat(b).contains("रोजी खर्चाची मंजुरी बंद केली. प्रतीक्षेत असलेले खर्च"));
    }

    /** One message for each real change: pressed twice, saved with the same value, refused, or by two people at the same moment. */
    @Test
    void oneForEachRealChange() throws Exception {
        Callable<Integer> press = () -> saveSetting(admin, true, null).andReturn().getResponse().getStatus();
        assertThat(both(press, press)).as("the same button twice at the same moment").containsExactlyInAnyOrder(200, 409);
        saveSetting(admin, true, 0L).andExpect(status().isOk()); // the same value: no change
        refused(saveSetting(treasurer, false, 0L), 403, "FORBIDDEN");
        process();
        assertThat(told(second)).hasSize(1);
        assertThat(told(treasurer)).hasSize(1);
        // two Admins switch it off at the same moment: one of them did it, the other one is told
        assertThat(both(() -> saveSetting(admin, false, 0L).andReturn().getResponse().getStatus(), () -> saveSetting(second, false, 0L).andReturn().getResponse().getStatus()))
                .containsExactlyInAnyOrder(200, 409);
        process();
        assertThat(told(treasurer)).hasSize(2);
        assertThat(told(admin).size() + told(second).size()).as("one before, and one of the two now").isEqualTo(2);
        List<String> changes = db.queryForList("select 'expense-approval:' || id from audit_log where society_id = ? and action = 'EXPENSE_SETTINGS_CHANGED'", String.class, admin.society().getId());
        assertThat(changes).hasSize(2);
        assertThat(db.queryForList("select request_key from notification_request where society_id = ?", String.class, admin.society().getId())).containsExactlyInAnyOrderElementsOf(changes);
        nobodyElse();
    }

    /** E-2: the only one left switches it off: nobody to tell, and no error. And who lost the roles before the message goes out is not told any more. */
    @Test
    void nobodyLeftToTell() throws Exception {
        saveSetting(admin, true, null).andExpect(status().isOk());
        db.update("update society_member set roles = '{OWNER}' where id = ?", second.member().getId());
        db.update("update society_member set status = 'DEACTIVATED' where id = ?", treasurer.member().getId());
        process();
        saveSetting(admin, false, 0L).andExpect(status().isOk());
        process();
        assertThat(told(second)).isEmpty();
        assertThat(told(treasurer)).isEmpty();
        assertThat(audit(admin)).hasSize(2);
    }

    /** AC-B060.5: the switch approves nothing (F-007 AC-5.5), and the audit rows are as before. */
    @Test
    void theExpensesStayAsTheyWere() throws Exception {
        saveSetting(admin, true, null).andExpect(status().isOk());
        String waiting = expense(treasurer);
        String rejected = expense(treasurer);
        reject(second, rejected, 0, "no bill attached").andExpect(status().isOk());
        saveSetting(admin, false, 0L).andExpect(status().isOk());
        fetch(admin, API + "/" + waiting).andExpect(jsonPath("$.status").value("WAITING_APPROVAL"));
        fetch(admin, API + "/" + rejected).andExpect(jsonPath("$.status").value("REJECTED"));
        change(treasurer, waiting, 0).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RECORDED"));
        assertThat(audit(admin)).extracting(r -> r.get("action")).filteredOn("EXPENSE_SETTINGS_CHANGED"::equals).hasSize(2);
    }
}
