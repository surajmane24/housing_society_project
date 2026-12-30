package com.hsp.expense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notification.NotificationTestSupport;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

/** F-007 US-8: who is told what about the approval, and who never is. */
class ExpenseNotificationsIT extends ExpenseApiSupport {

    private static final String NEEDED = "EXPENSE_APPROVAL_NEEDED";
    private static final String DECIDED = "EXPENSE_DECIDED";

    @Autowired NotificationTestSupport nts;

    private LoggedIn sender;
    private LoggedIn admin;
    private LoggedIn second;
    private List<LoggedIn> others;

    @BeforeEach
    void society() {
        sender = colleague(treasurer(), "Asha Patil", Role.TREASURER, Role.SOCIETY_ADMIN);
        admin = colleague(sender, "Ravi Kale", Role.SOCIETY_ADMIN);
        second = colleague(sender, "Uma Rao", Role.TREASURER, Role.OWNER);
        others = List.of(colleague(sender, "Mina Member", Role.COMMITTEE_MEMBER), colleague(sender, "Om Owner", Role.OWNER), colleague(sender, "Tara Tenant", Role.TENANT),
                colleague(sender, "Fay Family", Role.FAMILY_MEMBER), colleague(treasurer(), "Other Society", Role.SOCIETY_ADMIN));
        approval(sender, true);
    }

    private void process() {
        nts.process(sender.society().getId());
    }

    private List<String> bodies(LoggedIn who, String type) {
        return nts.inboxOf(who.member().getId()).stream().filter(i -> type.equals(i.get("type"))).map(i -> (String) i.get("body")).toList();
    }

    private List<Map<String, Object>> requests() {
        return db.queryForList("select type, request_key, source_kind, source_id::text as source, flat_id from notification_request where society_id = ? order by created_at, id", sender.society().getId());
    }

    private void nobodyElseGotAnything() {
        for (LoggedIn who : others) {
            assertThat(nts.inboxOf(who.member().getId())).as("%s", who.member().getId()).isEmpty();
            assertThat(nts.deliveriesOf(who.member().getId())).isEmpty();
        }
    }

    private void language(LoggedIn who, String code) {
        db.update("update person set language = ? where id = (select person_id from society_member where id = ?)", code, who.member().getId());
    }

    /** AC-8.1: everybody who can approve, once, by inbox, push and e-mail, in his language; never the Sender, although he is an Admin too. */
    @Test
    void approvalNeeded() throws Exception {
        language(second, "hi");
        LoggedIn gone = colleague(sender, "Gone Person", Role.TREASURER);
        db.update("update society_member set status = 'DEACTIVATED' where id = ?", gone.member().getId());
        String id = expense(sender);
        assertThat(requests()).singleElement().satisfies(r -> assertThat(r).containsEntry("type", NEEDED).containsEntry("request_key", "expense:" + id + ":sent:1").containsEntry("source_kind", "EXPENSE")
                .containsEntry("source", id).containsEntry("flat_id", null));
        process();
        process();
        assertThat(bodies(admin, NEEDED)).containsExactly("Expense waiting for approval: Sharma Electricals, ₹12,500.00, Repairs and maintenance");
        assertThat(bodies(second, NEEDED)).containsExactly("खर्च मंज़ूरी की प्रतीक्षा में: Sharma Electricals, ₹12,500.00, मरम्मत और रखरखाव");
        assertThat(nts.inboxOf(sender.member().getId())).isEmpty();
        assertThat(nts.deliveriesOf(sender.member().getId())).isEmpty();
        assertThat(nts.inboxOf(gone.member().getId())).isEmpty();
        assertThat(nts.deliveriesOf(admin.member().getId())).extracting(d -> d.get("channel")).containsExactlyInAnyOrder("PUSH", "EMAIL");
        nobodyElseGotAnything();
    }

    /** AC-8.1: also a changed Recorded expense and one that is sent again; a correction while it waits is no second message. */
    @Test
    void noSecondOnChange() throws Exception {
        String id = expense(sender);
        change(sender, id, 0, "amount", "13000.00").andExpect(status().isOk());
        process();
        assertThat(bodies(admin, NEEDED)).hasSize(1);
        reject(admin, id, 1, "no bill attached").andExpect(status().isOk());
        change(sender, id, 2, "amount", "14000.00").andExpect(status().isOk());
        change(sender, id, 3, "amount", "15000.00").andExpect(status().isOk());
        process();
        assertThat(bodies(admin, NEEDED)).hasSize(2);
        assertThat(bodies(second, NEEDED).getFirst()).contains("₹14,000.00");
        assertThat(requests()).extracting(r -> r.get("request_key")).containsExactly("expense:" + id + ":sent:1", "expense:" + id + ":decided:1", "expense:" + id + ":sent:2");

        approval(sender, false);
        String recorded = expense(sender);
        approval(sender, true);
        change(admin, recorded, 0).andExpect(status().isOk());
        process();
        assertThat(bodies(sender, NEEDED)).as("now Ravi is the Sender").hasSize(1);
        assertThat(bodies(admin, NEEDED)).hasSize(2);
        assertThat(bodies(second, NEEDED)).hasSize(3);
    }

    /** AC-8.2: the Sender alone, without the reason. */
    @Test
    void decided() throws Exception {
        String approved = expense(sender);
        approve(admin, approved, 0).andExpect(status().isOk());
        String rejected = expense(sender, "vendor", "MSEDCL", "amount", "18200.75");
        reject(second, rejected, 0, "secretreasonXY").andExpect(status().isOk());
        process();
        process();
        assertThat(bodies(sender, DECIDED)).containsExactlyInAnyOrder("Expense approved: Sharma Electricals, ₹12,500.00.", "Expense rejected: MSEDCL, ₹18,200.75.\nOpen it to see the reason.");
        assertThat(nts.inboxOf(sender.member().getId())).extracting(i -> i.get("title")).containsExactlyInAnyOrder("Expense approved", "Expense rejected");
        assertThat(nts.deliveriesOf(sender.member().getId())).hasSize(4).filteredOn(d -> "PUSH".equals(d.get("channel"))).extracting(d -> d.get("body"))
                .contains("Expense rejected: MSEDCL, ₹18,200.75. Open it to see the reason.");
        assertThat(bodies(admin, DECIDED)).isEmpty();
        assertThat(bodies(second, DECIDED)).isEmpty();
        assertThat(bodies(admin, NEEDED)).as("decided before anybody was told: nothing waits any more").isEmpty();
        assertThat(db.queryForList("select body from notification where society_id = ?", String.class, sender.society().getId()).toString()).doesNotContain("secretreason");
        assertThat(db.queryForList("select placeholder_values::text from notification_request where society_id = ?", String.class, sender.society().getId()).toString()).doesNotContain("secretreason");
        nobodyElseGotAnything();
    }

    /** AC-8.2: not when he lost the role or was deactivated in the meantime. */
    @Test
    void theSenderIsNotToldWhenHeMayNotSeeExpenses() throws Exception {
        String one = expense(sender);
        String two = expense(second);
        approve(admin, one, 0).andExpect(status().isOk());
        reject(admin, two, 0, "no bill attached").andExpect(status().isOk());
        db.update("update society_member set roles = '{OWNER}' where id = ?", second.member().getId());
        db.update("update society_member set status = 'DEACTIVATED' where id = ?", sender.member().getId());
        process();
        assertThat(nts.inboxOf(sender.member().getId())).isEmpty();
        assertThat(nts.inboxOf(second.member().getId())).isEmpty();
    }

    /** AC-8.3: "Open" leads to the expense, also when it was cancelled, and is not offered to a person who may not see expenses any more. */
    @Test
    void open() throws Exception {
        String id = expense(sender);
        process();
        String item = nts.inboxOf(second.member().getId()).getFirst().get("id").toString();
        for (boolean cancelled : new boolean[] {false, true}) {
            if (cancelled) {
                cancel(sender, id, 0, "typed twice").andExpect(status().isOk());
            }
            fetch(second, "/api/v1/me/inbox-items/" + item).andExpect(status().isOk()).andExpect(jsonPath("$.source.kind").value("EXPENSE")).andExpect(jsonPath("$.source.id").value(id))
                    .andExpect(jsonPath("$.source.available").value(true));
            fetch(second, API + "/" + id).andExpect(status().isOk());
        }
        db.update("update society_member set roles = '{OWNER}' where id = ?", second.member().getId());
        fetch(second, "/api/v1/me/inbox-items/" + item).andExpect(status().isOk()).andExpect(jsonPath("$.source.available").value(false));
        refused(fetch(second, API + "/" + id), 403, "FORBIDDEN");
    }

    /** AC-8.4: the same save twice, one after the other and at the same moment; a decision sent twice too. */
    @Test
    void sameSaveOnce() throws Exception {
        String key = UUID.randomUUID().toString();
        create(sender, key, form()).andExpect(status().isCreated());
        create(sender, key, form()).andExpect(status().isOk());
        String again = UUID.randomUUID().toString();
        both(() -> create(sender, again, form()), () -> create(sender, again, form()));
        process();
        assertThat(bodies(admin, NEEDED)).hasSize(2);
        String id = db.queryForObject("select id::text from expense where request_key = ?::uuid", String.class, key);
        both(() -> approve(admin, id, 0), () -> approve(second, id, 0));
        process();
        assertThat(bodies(sender, DECIDED)).hasSize(1);
    }

    /** AC-8.5, 1.8: recorded, changed while the setting is Off, cancelled, refused: silence. */
    @Test
    void noneWhenRecorded() throws Exception {
        String waiting = expense(sender);
        process();
        int before = requests().size();
        cancel(sender, waiting, 0, "typed twice").andExpect(status().isOk());
        invalid(create(sender, form("amount", "0")), "amount");
        create(sender, form("fileIds", List.of(UUID.randomUUID().toString()))).andExpect(status().isNotFound());
        approval(sender, false);
        String id = expense(sender);
        change(admin, id, 0, "amount", "1.00").andExpect(status().isOk());
        cancel(admin, id, 1, "typed twice").andExpect(status().isOk());
        saveSetting(admin, true, db.queryForObject("select version from expense_settings where society_id = ?", Long.class, sender.society().getId())).andExpect(status().isOk());
        String own = expense(sender);
        refused(approve(sender, own, 0), 409, "EXPENSE_OWN_APPROVAL");
        // B-060: the switch has a message of its own, about no expense
        assertThat(requests()).filteredOn(r -> "EXPENSE_APPROVAL_SWITCHED".equals(r.get("type"))).singleElement().satisfies(r -> assertThat(r.get("source")).isNull());
        assertThat(requests()).filteredOn(r -> !"EXPENSE_APPROVAL_SWITCHED".equals(r.get("type"))).hasSize(before + 1);
        nobodyElseGotAnything();
    }

    /** AC-1.9, 8.6: a hostile vendor is only text, and a character that hides something does not reach a message. */
    @Test
    void plainText() throws Exception {
        String typed = "A<script>alert(1)</script> {amount} http://x.test";
        expense(sender, "vendor", typed);
        process();
        assertThat(bodies(admin, NEEDED)).containsExactly("Expense waiting for approval: " + typed + ", ₹12,500.00, Repairs and maintenance");
    }

    /** AC-8.6: every category and both decisions have their text in every language, and nothing of a file is in any of them. */
    @Test
    void everyLanguage() throws Exception {
        language(admin, "mr");
        language(second, "hi");
        String file = pdf(sender);
        for (com.hsp.expense.entity.ExpenseCategory c : com.hsp.expense.entity.ExpenseCategory.values()) {
            expense(sender, "category", c.name());
        }
        String mine = expense(second, "fileIds", List.of(pdf(second)));
        reject(admin, mine, 0, "no bill attached").andExpect(status().isOk());
        String theirs = expense(admin);
        approve(sender, theirs, 0).andExpect(status().isOk());
        expense(sender, "fileIds", List.of(file));
        process();
        int all = com.hsp.expense.entity.ExpenseCategory.values().length + 1;
        assertThat(bodies(admin, NEEDED)).hasSize(all).allSatisfy(b -> assertThat(b).startsWith("खर्च मंजुरीच्या प्रतीक्षेत: "));
        assertThat(bodies(second, NEEDED)).hasSize(all).allSatisfy(b -> assertThat(b).startsWith("खर्च मंज़ूरी की प्रतीक्षा में: "));
        assertThat(bodies(second, DECIDED)).containsExactly("खर्च नामंज़ूर हुआ: Sharma Electricals, ₹12,500.00.\nकारण देखने के लिए इसे खोलें।");
        assertThat(bodies(admin, DECIDED)).containsExactly("खर्च मंजूर झाला: Sharma Electricals, ₹12,500.00.");
        assertThat(db.queryForObject("select count(*) from notification_request where society_id = ? and status <> 'DONE'", Integer.class, sender.society().getId())).isZero();
        String texts = db.queryForList("select title || ' ' || body from notification where society_id = ?", String.class, sender.society().getId()).toString();
        assertThat(texts).doesNotContain(file, "expense-files", "http", "null", "{");
        for (LoggedIn who : List.of(admin, second)) {
            assertThat(nts.inboxOf(who.member().getId()).toString()).as("no English left over").doesNotContain("Expense ", "approved", "rejected", "Open it");
        }
    }

    /** AC-8.7: both types are under "Committee alerts": the switch of the person holds, and the log of the committee has them. */
    @Test
    void settingsAndLog() throws Exception {
        send(admin, put("/api/v1/me/notification-settings").contentType(MediaType.APPLICATION_JSON).content("{\"preferences\":[{\"category\":\"COMMITTEE_ALERTS\",\"channel\":\"PUSH\",\"enabled\":false}]}"))
                .andExpect(status().isOk());
        String id = expense(sender);
        process();
        assertThat(nts.deliveriesOf(admin.member().getId())).filteredOn(d -> "PUSH".equals(d.get("channel"))).singleElement().satisfies(d -> assertThat(d).containsEntry("status", "SKIPPED"));
        assertThat(nts.deliveriesOf(second.member().getId())).filteredOn(d -> "PUSH".equals(d.get("channel"))).singleElement().satisfies(d -> assertThat(d.get("status")).isNotEqualTo("SKIPPED"));
        approve(admin, id, 0).andExpect(status().isOk());
        process();
        for (LoggedIn who : List.of(admin, second)) {
            // the treasurer the society began with, Ravi and Uma are told that it waits, and Asha that it is approved
            fetch(who, "/api/v1/notifications?category=COMMITTEE_ALERTS").andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(4));
            fetch(who, "/api/v1/notifications?type=" + DECIDED).andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(1));
        }
        fetch(admin, "/api/v1/me/inbox-items?category=COMMITTEE_ALERTS").andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(1));
        refused(fetch(others.getFirst(), "/api/v1/notifications"), 403, "FORBIDDEN");
    }
}
