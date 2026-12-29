package com.hsp.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.List;
import org.junit.jupiter.api.Test;

/** F-008 US-6 on the server: change and withdraw what is published. */
class NoticeChangeWithdrawIT extends NoticeApiSupport {

    /** AC-6.1, 6.2, 6.7. */
    @Test
    void titleOrTextMakeItUpdatedTheRestDoesNot() throws Exception {
        LoggedIn a = manager();
        LoggedIn b = person(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        String id = published(a);
        Object publishedAt = row(id).get("published_at");
        change(b, id, 0, "category", "NEWS", "showUntil", today().plusDays(1).toString()).andExpect(status().isOk()).andExpect(jsonPath("$.updatedAt").doesNotExist())
                .andExpect(jsonPath("$.manage.changedBy.name").value("Ravi Kale")).andExpect(jsonPath("$.manage.changedAt").exists());
        change(b, id, 1, "category", "NEWS", "text", "Other text").andExpect(status().isOk()).andExpect(jsonPath("$.updatedAt").exists()).andExpect(jsonPath("$.text").value("Other text"));
        Object updated = row(id).get("content_changed_at");
        change(b, id, 2, "text", "Other text").andExpect(status().isOk());
        assertThat(row(id)).as("only the category").containsEntry("content_changed_at", updated).containsEntry("published_at", publishedAt).containsEntry("status", "PUBLISHED");
        change(b, id, 3, "title", "Secret title", "text", "Other text").andExpect(status().isOk());
        assertThat(row(id).get("content_changed_at")).isNotEqualTo(updated);
        assertThat(actions(a)).filteredOn("NOTICE_CHANGED"::equals).hasSize(4);
        assertThat((String) audit(a).getLast().get("detail")).contains("title").doesNotContain("category", "Secret", "\"text\"");
    }

    /** AC-6.3. */
    @Test
    void theRulesOfADraftHold() throws Exception {
        LoggedIn a = manager();
        String id = published(a);
        invalid(change(a, id, 0, "title", "ab", "text", "", "showUntil", today().minusDays(1).toString()), "title", "text", "showUntil");
        change(a, id, 0).andExpect(status().isOk());
        refused(change(a, id, 0, "title", "Lost title"), 409, "CONCURRENT_MODIFICATION");
        assertThat(row(id)).containsEntry("title", "Water supply off");
    }

    /** R-9: a typing error in an expired notice is corrected and it stays expired. */
    @Test
    void anExpiredNoticeCanBeCorrected() throws Exception {
        LoggedIn a = manager();
        String last = today().toString();
        String id = published(a, "showUntil", last);
        clock.setToday(today().plusDays(3));
        change(again(a), id, 0, "title", "Water supply", "showUntil", last).andExpect(status().isOk()).andExpect(jsonPath("$.manage.state").value("EXPIRED")).andExpect(jsonPath("$.updatedAt").exists());
        change(again(a), id, 1, "title", "Water supply", "showUntil", today().toString()).andExpect(status().isOk()).andExpect(jsonPath("$.manage.state").value("PUBLISHED"));
    }

    /** AC-6.4, 6.5, 13.3. */
    @Test
    void aWithdrawnNoticeIsFinal() throws Exception {
        LoggedIn a = manager();
        LoggedIn b = person(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        String id = published(a);
        withdraw(b, id, 0, "\u00a0 Wrong date \u3000").andExpect(status().isOk()).andExpect(jsonPath("$.manage.state").value("WITHDRAWN")).andExpect(jsonPath("$.manage.withdrawReason").value("Wrong date"))
                .andExpect(jsonPath("$.manage.withdrawnBy.name").value("Ravi Kale")).andExpect(jsonPath("$.manage.withdrawnAt").exists()).andExpect(jsonPath("$.manage.actions.change").value(false))
                .andExpect(jsonPath("$.manage.actions.publish").value(false)).andExpect(jsonPath("$.manage.actions.withdraw").value(false));
        assertThat(audit(a)).last().satisfies(r -> {
            assertThat(r).containsEntry("action", "NOTICE_WITHDRAWN").containsEntry("actor", b.person().getId().toString());
            assertThat((String) r.get("detail")).contains("Wrong date");
        });
        int rows = audit(a).size();
        refused(change(a, id, 1), 409, "NOTICE_WITHDRAWN");
        refused(withdraw(a, id, 1, "Once more"), 409, "NOTICE_WITHDRAWN");
        refused(publish(a, id, 1, false), 409, "NOTICE_ALREADY_PUBLISHED");
        refused(pin(a, id, 1), 409, "NOTICE_NOT_LIVE");
        refused(remove(a, id, 1), 409, "NOTICE_NOT_DRAFT");
        assertThat(row(id)).containsEntry("status", "WITHDRAWN").containsEntry("version", 1L);
        assertThat(audit(a)).hasSize(rows);
    }

    @Test
    void anExpiredNoticeCanBeWithdrawnADraftCannot() throws Exception {
        LoggedIn a = manager();
        refused(withdraw(a, draft(a), 0, "Wrong date"), 409, "NOTICE_NOT_PUBLISHED");
        String id = published(a, "showUntil", today().toString());
        clock.setToday(today().plusDays(1));
        withdraw(again(a), id, 0, "Wrong date").andExpect(status().isOk()).andExpect(jsonPath("$.manage.state").value("WITHDRAWN"));
    }

    /** AC-6.4, B-057: 5 characters after every kind of space is gone. */
    @Test
    void theReasonNeedsFiveCharacters() throws Exception {
        LoggedIn a = manager();
        String id = published(a);
        for (String reason : List.of("", "four", "four\u00a0\u2003\u3000", "x    ", "x\u200b\u200b\u200b\u200b", "\u2007\u202f\u0085\u00a0\u3000", "x".repeat(201), "wrong\ndate", "wrong\u202edate")) {
            invalid(withdraw(a, id, 0, reason), "reason");
        }
        invalid(postTo(a, API + "/" + id + "/withdraw", java.util.Map.of("version", 0)), "reason");
        invalid(postTo(a, API + "/" + id + "/withdraw", java.util.Map.of("reason", "Wrong date")), "version");
        assertThat(row(id)).containsEntry("status", "PUBLISHED").containsEntry("version", 0L);
        withdraw(a, id, 0, "\uD83D\uDE00".repeat(200)).andExpect(status().isOk());
    }

    /** The joiner that Devanagari needs stays in the audit row. */
    @Test
    void aReasonInMarathiIsKeptAsTyped() throws Exception {
        LoggedIn a = manager();
        String reason = "\u0915\u094d\u200d\u0937 \u0924\u093e\u0930\u0940\u0916 \u091a\u0941\u0915\u0932\u0940";
        withdraw(a, published(a), 0, reason).andExpect(status().isOk());
        String kept = db.queryForObject("select detail->>'reason' from audit_log where society_id = ? and action = 'NOTICE_WITHDRAWN'", String.class, a.society().getId());
        assertThat(kept).isEqualTo(reason);
    }

    /** AC-6.8, one after the other; at the same moment: {@code NoticeConcurrencyIT}. */
    @Test
    void whoComesSecondReadsChangedBySomeoneElse() throws Exception {
        LoggedIn a = manager();
        String id = published(a);
        change(a, id, 0, "title", "Other title").andExpect(status().isOk());
        refused(withdraw(a, id, 0, "Wrong date"), 409, "CONCURRENT_MODIFICATION");
        withdraw(a, id, 1, "Wrong date").andExpect(status().isOk());
        refused(change(a, id, 1, "title", "Third title"), 409, "CONCURRENT_MODIFICATION");
    }
}
