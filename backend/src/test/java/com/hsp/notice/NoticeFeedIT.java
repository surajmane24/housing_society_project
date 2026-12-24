package com.hsp.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** F-008 US-8 on the server: the feed N1. */
class NoticeFeedIT extends NoticeApiSupport {

    /** AC-5.1, 5.3, 8.1: pinned first, the newest pin on top; then the newest published. */
    @Test
    void theOrder() throws Exception {
        LoggedIn a = manager();
        LoggedIn o = owner(a, "Asha Rao");
        String one = published(a, "title", "One");
        clock.advance(Duration.ofSeconds(1));
        String two = published(a, "title", "Two");
        clock.advance(Duration.ofSeconds(1));
        published(a, "title", "Three");
        assertThat(titles(o, API)).containsExactly("Three", "Two", "One");
        clock.advance(Duration.ofSeconds(1));
        pin(a, two, 0).andExpect(status().isOk());
        clock.advance(Duration.ofSeconds(1));
        pin(a, one, 0).andExpect(status().isOk());
        assertThat(titles(o, API)).containsExactly("One", "Two", "Three");
        unpin(a, one, 1).andExpect(status().isOk());
        assertThat(titles(o, API)).containsExactly("Two", "Three", "One");
        fetch(o, API, "size", "2", "page", "1").andExpect(jsonPath("$.items[*].title", org.hamcrest.Matchers.contains("One"))).andExpect(jsonPath("$.totalItems").value(3));
    }

    /** AC-8.1: exactly these fields, and nothing that is only for managers (AC-10.5, 11.6). */
    @Test
    void whatAnItemHolds() throws Exception {
        LoggedIn a = manager();
        LoggedIn o = owner(a, "Asha Rao");
        published(a, "text", "one\n\ntwo" + "\uD83D\uDE00".repeat(300), "urgent", true, "showUntil", today().toString());
        for (LoggedIn who : List.of(o, a)) {
            Map<String, Object> item = read(fetch(who, API).andExpect(status().isOk()), "$.items[0]");
            assertThat(item).containsOnlyKeys("type", "id", "title", "category", "publishedAt", "textStart", "urgent", "pinned", "isNew", "pictures", "pdfs")
                    .containsEntry("type", "NOTICE").containsEntry("category", "WATER_ELECTRICITY").containsEntry("urgent", true).containsEntry("pinned", false).containsEntry("isNew", true)
                    .containsEntry("pictures", 0).containsEntry("pdfs", 0)
                    .containsEntry("textStart", "one  two" + "\uD83D\uDE00".repeat(192)); // 200 characters, no half emoji
        }
    }

    /** AC-8.3: also not for a manager, in the list, the search and the count. */
    @Test
    void onlyLiveNotices() throws Exception {
        LoggedIn a = manager();
        LoggedIn o = owner(a, "Asha Rao");
        draft(a, "title", "Draft one");
        withdraw(a, published(a, "title", "Withdrawn one"), 0, "Wrong date").andExpect(status().isOk());
        published(a, "title", "Expired one", "showUntil", today().toString());
        published(a, "title", "Live one");
        clock.setToday(today().plusDays(1));
        for (LoggedIn who : List.of(again(a), again(o))) {
            assertThat(titles(who, API)).containsExactly("Live one");
            assertThat(titles(who, API, "q", "one")).containsExactly("Live one");
            assertThat(titles(who, API, "unreadOnly", "true")).containsExactly("Live one");
            fetch(who, API).andExpect(jsonPath("$.totalItems").value(1));
        }
    }

    /** AC-8.2, 8.7. */
    @Test
    void newAndUnreadOnlyAreAboutTheCaller() throws Exception {
        LoggedIn a = manager();
        LoggedIn o = owner(a, "Asha Rao");
        LoggedIn other = owner(a, "Ravi Kale");
        String id = published(a, "title", "One", "category", "NEWS");
        published(a, "title", "Two");
        titles(o, API);
        assertThat(receipts(id)).as("the feed is no reading").isEmpty();
        open(o, id).andExpect(status().isOk());
        assertThat(titles(o, API, "unreadOnly", "true")).containsExactly("Two");
        assertThat(titles(o, API)).hasSize(2);
        fetch(o, API, "category", "NEWS").andExpect(jsonPath("$.items[0].isNew").value(false)).andExpect(jsonPath("$.totalItems").value(1));
        assertThat(titles(o, API, "unreadOnly", "true", "category", "NEWS")).isEmpty();
        assertThat(titles(other, API, "unreadOnly", "true")).hasSize(2);
        // a content change makes it "Updated", not "New" again
        change(a, id, 0, "text", "Other text", "category", "NEWS").andExpect(status().isOk());
        assertThat(titles(o, API, "unreadOnly", "true")).containsExactly("Two");
    }

    @Test
    void theSearchTakesEverythingAsTyped() throws Exception {
        LoggedIn a = manager();
        LoggedIn o = owner(a, "Asha Rao");
        published(a, "title", "100% water", "text", "path C:\\temp a_b");
        published(a, "title", "100 water", "text", "axb");
        assertThat(titles(o, API, "q", "0%")).containsExactly("100% water");
        assertThat(titles(o, API, "q", "a_b")).containsExactly("100% water");
        assertThat(titles(o, API, "q", ":\\t")).containsExactly("100% water");
        assertThat(titles(o, API, "q", "%%")).isEmpty();
        assertThat(titles(o, API, "q", "__")).isEmpty();
        assertThat(titles(o, API, "q", "\\\\")).isEmpty();
        assertThat(titles(o, API, "q", "\u00a0WATER ")).hasSize(2);
        invalid(fetch(o, API, "q", "a"), "q");
        invalid(fetch(o, API, "q", "x".repeat(101)), "q");
        fetch(o, API, "category", "FOOD").andExpect(status().isBadRequest());
        fetch(o, API, "sort", "publishedAt,asc").andExpect(status().isBadRequest());
        fetch(o, API, "size", "101").andExpect(status().isBadRequest());
    }

    /** AC-8.5, 8.6. */
    @Test
    void severalFlatsSeeItOnceAndAJoinerSeesOldNotices() throws Exception {
        LoggedIn a = manager();
        String id = published(a);
        LoggedIn o = person(a, "Asha Rao", Role.OWNER, Role.TREASURER);
        link(o, flat(a), "OWNER", null);
        link(o, flat(a), "FAMILY", null);
        String body = fetch(o, API).andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].isNew").value(true)).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(body, "$.items[*].id")).containsExactly(id);
    }

    /** AC-10.2 to 10.4: one refusal for everybody who is no reader, whatever they ask for. */
    @Test
    void whoIsNotLinkedGetsOneAnswer() throws Exception {
        LoggedIn a = manager();
        String id = published(a);
        LoggedIn waiting = person(a, "Asha Rao", Role.OWNER);
        LoggedIn left = person(a, "Ravi Kale", Role.TENANT);
        UUID old = flat(a);
        UUID current = flat(a);
        link(left, old, "TENANT", today().minusDays(5));
        link(left, current, "FAMILY", null);
        assertThat(titles(left, API)).hasSize(1);
        moveOut(left, old);
        open(left, id).andExpect(status().isOk()); // still linked to another flat
        moveOut(left, current);
        for (LoggedIn who : List.of(waiting, left)) {
            refused(fetch(who, API), 403, "NOTICES_NOT_LINKED").andExpect(jsonPath("$.detail").value("Notices appear here once the committee has linked you to your flat."));
            refused(open(who, id), 403, "NOTICES_NOT_LINKED");
            refused(open(who, UUID.randomUUID().toString()), 403, "NOTICES_NOT_LINKED");
        }
        fetch(null, API).andExpect(status().isUnauthorized());
        open(null, id).andExpect(status().isUnauthorized());
        link(waiting, flat(a), "OWNER", null);
        assertThat(titles(waiting, API)).hasSize(1);
    }
}
