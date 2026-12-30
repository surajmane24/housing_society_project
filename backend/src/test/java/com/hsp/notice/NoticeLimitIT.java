package com.hsp.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.PressAgain;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.time.DateText;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

/** B-067 (D-3, D-22): 20 normal notices of a society in 24 hours. The figure of the settings and the texts: {@code NoticePublishLimitsTest}. */
class NoticeLimitIT extends NoticeApiSupport {

    private static final int MOST = 20;

    private Instant publishedAt(String id) {
        return ((Timestamp) row(id).get("published_at")).toInstant();
    }

    private int messages(LoggedIn of) {
        return db.queryForObject("select count(*) from notification_request where society_id = ? and type like 'NOTICE%'", Integer.class, of.society().getId());
    }

    /** AC-B067.1: also the edge of the 24 hours. A withdrawn notice keeps its place; a change and a draft need none; another society has its own. */
    @Test
    void theTwentyFirstIsRefusedAndStaysADraft() throws Exception {
        LoggedIn a = manager();
        String first = published(a);
        clock.advance(Duration.ofSeconds(1));
        for (int i = 2; i < MOST; i++) {
            published(a);
        }
        String last = draft(a);
        publish(person(a, "Ravi Kale", Role.SOCIETY_ADMIN), last, 0, false).andExpect(status().isOk());
        withdraw(a, last, 1, "Wrong date").andExpect(status().isOk());
        Instant next = publishedAt(first).plus(Duration.ofHours(24));

        String more = draft(a);
        int records = audit(a).size();
        var answer = refused(publish(a, more, 0, false), 409, "NOTICE_LIMIT").andExpect(jsonPath("$.retryAt").value(next.toString())).andExpect(jsonPath("$.most").value(MOST));
        assertThat((String) read(answer, "$.detail")).isEqualTo("At most 20 notices in 24 hours. The next one is possible after " + DateText.dateTime(next) + ".");
        assertThat(row(more)).containsEntry("status", "DRAFT").containsEntry("version", 0L).containsEntry("title", "Water supply off");
        int notices = count("notice", a);
        refused(create(a, form("publish", true)), 409, "NOTICE_LIMIT");
        assertThat(count("notice", a)).as("the refused form left nothing").isEqualTo(notices);
        assertThat(messages(a)).isEqualTo(MOST);
        assertThat(audit(a)).hasSize(records);

        change(a, first, 0, "title", "Water again").andExpect(status().isOk());
        assertThat(messages(a)).as("a change sends nothing and needs no place").isEqualTo(MOST);
        published(manager());

        clock.advance(Duration.between(clock.instant(), next.minusMillis(500)));
        refused(publish(again(a), more, 0, false), 409, "NOTICE_LIMIT");
        clock.advance(Duration.ofMillis(501));
        publish(again(a), more, 0, false).andExpect(status().isOk());
        refused(create(again(a), form("publish", true)), 409, "NOTICE_LIMIT");
    }

    /** A form that was published and is sent again is no new notice, also at the limit. */
    @Test
    void theSameFormAgainAtTheLimit() throws Exception {
        LoggedIn a = manager();
        String key = UUID.randomUUID().toString();
        String id = read(create(a, key, form("publish", true)).andExpect(status().isCreated()), "$.id");
        for (int i = 1; i < MOST; i++) {
            published(a);
        }
        create(a, key, form("publish", true)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
    }

    /** AC-B067.2: many presses of two managers at the same moment, one place. */
    @Test
    void oneOfManyTakesTheLastPlace() throws Exception {
        LoggedIn a = manager();
        LoggedIn b = person(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        for (int i = 1; i < MOST; i++) {
            published(a);
        }
        List<Callable<MockHttpServletResponse>> presses = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            LoggedIn who = i % 2 == 0 ? a : b;
            String id = draft(a);
            presses.add(() -> PressAgain.answer(() -> press(who, id)));
        }
        List<MockHttpServletResponse> answers = together(presses);
        assertThat(answers).filteredOn(r -> r.getStatus() == 200).hasSize(1);
        assertThat(answers).filteredOn(r -> r.getStatus() == 409).hasSize(7).allSatisfy(r -> assertThat(r.getContentAsString()).contains("NOTICE_LIMIT"));
        assertThat(messages(a)).isEqualTo(MOST);
    }

    private MockHttpServletResponse press(LoggedIn who, String id) throws Exception {
        return publish(who, id, 0, false).andReturn().getResponse();
    }

    /** AC-B067.3, E-4: the 20th normal one and an Urgent one at the same moment both go out; each kind stops at its own number. */
    @Test
    void urgentNoticesHaveTheirOwnPlaces() throws Exception {
        LoggedIn a = manager();
        LoggedIn b = person(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        published(a, "urgent", true);
        published(a, "urgent", true);
        for (int i = 1; i < MOST; i++) {
            published(a);
        }
        String normal = draft(a);
        String urgent = draft(a);
        assertThat(both(() -> PressAgain.status(() -> publish(a, normal, 0, false).andReturn().getResponse()), () -> PressAgain.status(() -> publish(b, urgent, 0, true).andReturn().getResponse())))
                .containsExactly(200, 200);
        refused(create(a, form("publish", true)), 409, "NOTICE_LIMIT");
        refused(create(a, form("publish", true, "urgent", true)), 409, "NOTICE_URGENT_LIMIT");
        assertThat(messages(a)).isEqualTo(MOST + 3);
    }
}
