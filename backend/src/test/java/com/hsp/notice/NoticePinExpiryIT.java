package com.hsp.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.time.BusinessTime;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;

/** F-008 US-5 on the server: pin, unpin and the last day. */
class NoticePinExpiryIT extends NoticeApiSupport {

    private void timeInIndia(LocalDate day, String time) {
        clock.advance(Duration.between(clock.instant(), day.atTime(LocalTime.parse(time)).atZone(BusinessTime.ASIA_KOLKATA).toInstant()));
    }

    /** AC-5.1 to 5.4. */
    @Test
    void threePinsAtMost() throws Exception {
        LoggedIn a = manager();
        String first = published(a);
        String second = published(a);
        published(a, "pinned", true);
        pin(a, first, 0).andExpect(status().isOk()).andExpect(jsonPath("$.pinned").value(true)).andExpect(jsonPath("$.updatedAt").doesNotExist())
                .andExpect(jsonPath("$.manage.changedAt").doesNotExist()).andExpect(jsonPath("$.manage.actions.pin").value(false)).andExpect(jsonPath("$.manage.actions.unpin").value(true));
        pin(a, second, 0).andExpect(status().isOk());
        String fourth = published(a);
        refused(pin(a, fourth, 0), 409, "NOTICE_PIN_LIMIT");
        refused(create(a, form("publish", true, "pinned", true)), 409, "NOTICE_PIN_LIMIT");
        assertThat(count("notice", a)).as("the refused form left nothing").isEqualTo(4);
        refused(unpin(a, first, 0), 409, "CONCURRENT_MODIFICATION");
        unpin(a, first, 1).andExpect(status().isOk()).andExpect(jsonPath("$.pinned").value(false));
        pin(a, fourth, 0).andExpect(status().isOk());
        assertThat(actions(a)).filteredOn("NOTICE_PINNED"::equals).hasSize(4);
        assertThat(actions(a)).filteredOn("NOTICE_UNPINNED"::equals).hasSize(1);
        published(manager(), "pinned", true); // another society has its own three
    }

    /** The same action again changes nothing and writes no audit row, also at the limit. */
    @Test
    void pinningAPinnedNoticeDoesNothing() throws Exception {
        LoggedIn a = manager();
        String id = published(a, "pinned", true);
        published(a, "pinned", true);
        published(a, "pinned", true);
        int rows = audit(a).size();
        Object at = row(id).get("pinned_at");
        pin(a, id, 0).andExpect(status().isOk()).andExpect(jsonPath("$.manage.version").value(0));
        assertThat(row(id)).containsEntry("pinned_at", at);
        unpin(a, id, 0).andExpect(status().isOk());
        unpin(a, id, 1).andExpect(status().isOk()).andExpect(jsonPath("$.manage.version").value(1));
        assertThat(audit(a)).hasSize(rows + 1);
    }

    @Test
    void onlyALiveNoticeIsPinned() throws Exception {
        LoggedIn a = manager();
        String draft = draft(a);
        refused(pin(a, draft, 0), 409, "NOTICE_NOT_LIVE");
        refused(unpin(a, draft, 0), 409, "NOTICE_NOT_LIVE");
        String withdrawn = published(a);
        withdraw(a, withdrawn, 0, "Wrong date").andExpect(status().isOk());
        refused(pin(a, withdrawn, 1), 409, "NOTICE_NOT_LIVE");
        String expired = published(a, "showUntil", today().toString());
        clock.setToday(today().plusDays(1));
        refused(pin(again(a), expired, 0), 409, "NOTICE_NOT_LIVE");
    }

    /** AC-5.5, 5.8: 23:59 and 00:00 in India; an expired pin frees its place at that moment and does not come back. */
    @Test
    void theLastDayEndsAtMidnightInIndia() throws Exception {
        LoggedIn a = manager();
        LocalDate last = today().plusDays(2);
        String id = published(a, "title", "Pinned one", "pinned", true, "showUntil", last.toString());
        published(a, "pinned", true);
        published(a, "pinned", true);
        String other = published(a);
        timeInIndia(last, "23:59:30");
        LoggedIn late = again(a);
        assertThat(titles(late, ALL, "status", "PUBLISHED")).contains("Pinned one");
        refused(pin(late, other, 0), 409, "NOTICE_PIN_LIMIT");
        timeInIndia(last.plusDays(1), "00:00:00");
        assertThat(titles(late, ALL, "status", "PUBLISHED")).doesNotContain("Pinned one");
        fetch(late, ALL, "status", "EXPIRED").andExpect(jsonPath("$.items[0].title").value("Pinned one")).andExpect(jsonPath("$.items[0].state").value("EXPIRED"))
                .andExpect(jsonPath("$.items[0].pinned").value(false));
        pin(late, other, 0).andExpect(status().isOk());
        // AC-5.7: live again at its old time, not pinned, no message, not "Updated"
        Object publishedAt = row(id).get("published_at");
        change(late, id, 0, "title", "Pinned one", "showUntil", null).andExpect(status().isOk()).andExpect(jsonPath("$.manage.state").value("PUBLISHED")).andExpect(jsonPath("$.pinned").value(false))
                .andExpect(jsonPath("$.updatedAt").doesNotExist());
        assertThat(row(id)).containsEntry("pinned_at", null).containsEntry("published_at", publishedAt);
        refused(pin(late, id, 1), 409, "NOTICE_PIN_LIMIT");
    }

    /** AC-5.6. */
    @Test
    void withoutALastDayItNeverExpires() throws Exception {
        LoggedIn a = manager();
        published(a, "title", "For ever");
        clock.setToday(today().plusYears(20));
        assertThat(titles(again(person(a, "Ravi Kale", Role.COMMITTEE_MEMBER)), ALL, "status", "PUBLISHED")).containsExactly("For ever");
    }

    /** AC-5.8. */
    @Test
    void aWithdrawnNoticeFreesItsPin() throws Exception {
        LoggedIn a = manager();
        String id = published(a, "pinned", true);
        published(a, "pinned", true);
        published(a, "pinned", true);
        withdraw(a, id, 0, "Wrong date").andExpect(status().isOk()).andExpect(jsonPath("$.pinned").value(false));
        published(a, "pinned", true);
        assertThat(row(id)).containsEntry("pinned_at", null);
    }
}
