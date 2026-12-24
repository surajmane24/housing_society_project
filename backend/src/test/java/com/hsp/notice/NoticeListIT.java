package com.hsp.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** F-008 US-7 on the server: the committee's list of all notices (N3). The states are set in the database, so only the list is tried here. */
class NoticeListIT extends NoticeApiSupport {

    /** @param published how many days ago */
    private String notice(LoggedIn a, String title, String status, int published, LocalDate showUntil, Object... changes) throws Exception {
        Object[] all = java.util.stream.Stream.concat(java.util.stream.Stream.of("title", title), java.util.stream.Stream.of(changes)).toArray();
        String id = draft(a, all);
        if (!"DRAFT".equals(status)) {
            boolean withdrawn = "WITHDRAWN".equals(status);
            db.update("update notice set status = ?, published_at = now() - make_interval(days => ?), published_by_member_id = created_by_member_id, show_until = ?, withdrawn_at = "
                    + (withdrawn ? "now()" : "null") + ", withdrawn_by_member_id = " + (withdrawn ? "created_by_member_id" : "null") + ", withdraw_reason = "
                    + (withdrawn ? "'Wrong date'" : "null") + " where id = ?::uuid", status, published, showUntil, id);
        }
        return id;
    }

    /** AC-7.1, 7.2: every status, newest first, a draft by its last change; filters; sort. */
    @Test
    void everyStatusWithFiltersAndSort() throws Exception {
        LoggedIn a = manager();
        String live = notice(a, "Live", "PUBLISHED", 1, today());
        notice(a, "Expired", "PUBLISHED", 3, today().minusDays(1), "category", "MEETINGS");
        notice(a, "Withdrawn", "WITHDRAWN", 2, null);
        notice(a, "Draft", "DRAFT", 0, null, "category", "MEETINGS");
        db.update("update notice set urgent = true, pinned_at = now() where id = ?::uuid", live);
        assertThat(titles(a, ALL)).containsExactly("Draft", "Live", "Withdrawn", "Expired");
        assertThat(titles(a, ALL, "sort", "publishedAt,desc")).containsExactly("Draft", "Live", "Withdrawn", "Expired");
        assertThat(titles(a, ALL, "sort", "publishedAt,asc")).containsExactly("Expired", "Withdrawn", "Live", "Draft");
        assertThat(titles(a, ALL, "status", "PUBLISHED")).containsExactly("Live");
        assertThat(titles(a, ALL, "status", "EXPIRED")).containsExactly("Expired");
        assertThat(titles(a, ALL, "status", "WITHDRAWN")).containsExactly("Withdrawn");
        assertThat(titles(a, ALL, "status", "DRAFT")).containsExactly("Draft");
        assertThat(titles(a, ALL, "category", "MEETINGS")).containsExactly("Draft", "Expired");
        assertThat(titles(a, ALL, "category", "MEETINGS", "status", "EXPIRED")).containsExactly("Expired");
        assertThat(titles(a, ALL, "category", "SECURITY_SAFETY")).isEmpty();
        fetch(a, ALL).andExpect(jsonPath("$.totalItems").value(4)).andExpect(jsonPath("$.items[*].state", org.hamcrest.Matchers.contains("DRAFT", "PUBLISHED", "WITHDRAWN", "EXPIRED")))
                .andExpect(jsonPath("$.items[0].publishedAt").doesNotExist()).andExpect(jsonPath("$.items[1].urgent").value(true)).andExpect(jsonPath("$.items[1].pinned").value(true))
                .andExpect(jsonPath("$.items[1].showUntil").value(today().toString())).andExpect(jsonPath("$.items[1].files").value(0)).andExpect(jsonPath("$.items[1].publishedAt").exists())
                .andExpect(jsonPath("$.items[1].text").doesNotExist());
        fetch(a, ALL, "size", "2", "page", "1").andExpect(jsonPath("$.items[*].title", org.hamcrest.Matchers.contains("Withdrawn", "Expired"))).andExpect(jsonPath("$.totalItems").value(4));
    }

    @Test
    void aPinOfAnExpiredNoticeIsNoPin() throws Exception {
        LoggedIn a = manager();
        String id = notice(a, "Expired", "PUBLISHED", 3, today().minusDays(1));
        db.update("update notice set pinned_at = now() where id = ?::uuid", id);
        fetch(a, ALL).andExpect(jsonPath("$.items[0].pinned").value(false));
    }

    /** AC-7.2: title or text, any case, and the wildcards of LIKE are letters like any other. */
    @Test
    void theSearchTakesEverythingAsTyped() throws Exception {
        LoggedIn a = manager();
        draft(a, "title", "100% water", "text", "plain");
        draft(a, "title", "100 water", "text", "plain");
        draft(a, "title", "Wing a_b", "text", "plain");
        draft(a, "title", "Wing axb", "text", "plain");
        draft(a, "title", "Path", "text", "C:\\temp\\file");
        draft(a, "title", "\u092a\u093e\u0923\u0940 \u092a\u0941\u0930\u0935\u0920\u093e", "text", "\u0938\u0942\u091a\u0928\u093e");
        assertThat(titles(a, ALL, "q", "0%")).containsExactly("100% water");
        assertThat(titles(a, ALL, "q", "%%")).isEmpty();
        assertThat(titles(a, ALL, "q", "a_b")).containsExactly("Wing a_b");
        assertThat(titles(a, ALL, "q", "__")).isEmpty();
        assertThat(titles(a, ALL, "q", ":\\t")).containsExactly("Path");
        assertThat(titles(a, ALL, "q", "\\\\")).isEmpty();
        assertThat(titles(a, ALL, "q", "\\%")).isEmpty();
        assertThat(titles(a, ALL, "q", "\\file")).containsExactly("Path");
        assertThat(titles(a, ALL, "q", "\u00a0WATER\u3000")).containsExactlyInAnyOrder("100% water", "100 water");
        assertThat(titles(a, ALL, "q", "\u0938\u0942\u091a")).hasSize(1);
        assertThat(titles(a, ALL, "q", " \u00a0")).hasSize(6);
        assertThat(titles(a, ALL, "q", "' or 1=1 --")).isEmpty();
    }

    @Test
    void wrongParameters() throws Exception {
        LoggedIn a = manager();
        invalid(fetch(a, ALL, "q", "a"), "q");
        invalid(fetch(a, ALL, "q", "\u00a0a\u00a0"), "q");
        invalid(fetch(a, ALL, "q", "x".repeat(101)), "q");
        invalid(fetch(a, ALL, "q", "a\u0000b"), "q");
        fetch(a, ALL, "status", "LOST").andExpect(status().isBadRequest());
        fetch(a, ALL, "category", "FOOD").andExpect(status().isBadRequest());
        fetch(a, ALL, "sort", "title,asc").andExpect(status().isBadRequest());
        fetch(a, ALL, "size", "101").andExpect(status().isBadRequest());
    }

    /** AC-10.7. */
    @Test
    void onlyTheOwnSociety() throws Exception {
        draft(manager());
        assertThat(titles(manager(), ALL)).isEmpty();
    }
}
