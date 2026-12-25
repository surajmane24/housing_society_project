package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.Duration;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** F-009 AC-4.8, AC-14.10: "Open" of an Inbox item, and what opening the complaint does to it. Every person of design 10.3: {@link ComplaintVisibilityTableIT}. */
class ComplaintOpenIT extends ComplaintMessageSupport {

    private int unread(LoggedIn who) {
        return db.queryForObject("select count(*) from inbox_item where recipient_member_id = ? and read_at is null", Integer.class, who.member().getId());
    }

    /** The item stays (Q26) and says "no longer available", without a word about the complaint. */
    @Test
    void afterTheAccessEnded() throws Exception {
        LoggedIn a = handler();
        LoggedIn second = committee(a, "Meera Shah");
        LoggedIn raiser = person(a, "Ramesh Kulkarni", Role.OWNER);
        UUID flat = flat(a);
        link(raiser, flat, "OWNER", null);
        link(raiser, flat(a), "OWNER", null);
        String id = read(raise(raiser, form(flat)).andExpect(status().isCreated()), "$.id");
        done(a, id, "start");
        process(a);
        assertThat(canOpen(raiser)).isTrue();
        assertThat(canOpen(second)).isTrue();
        moveOut(raiser, flat);
        roles(second, "TREASURER");
        assertThat(canOpen(raiser)).isFalse();
        assertThat(canOpen(second)).isFalse();
        fetch(raiser, INBOX).andExpect(jsonPath("$.items.length()").value(1));
    }

    /** R-13: only his own items of this complaint, in both views; a push that is still held is not needed any more. */
    @Test
    void openingItMarksHisItemsRead() throws Exception {
        at(LocalTime.of(23, 0));
        LoggedIn a = withPhone(handler());
        LoggedIn second = committee(a, "Meera Shah");
        LoggedIn raiser = residentWithPhone(a, "Ramesh Kulkarni");
        String id = raised(raiser);
        String other = raised(raiser);
        done(a, id, "start");
        done(a, other, "start");
        process(a);
        assertThat(List.of(unread(a), unread(second), unread(raiser))).containsExactly(2, 2, 2);
        fetch(a, ALL).andExpect(status().isOk());
        fetch(raiser, MINE).andExpect(status().isOk());
        assertThat(List.of(unread(a), unread(second), unread(raiser))).as("a list opens nothing").containsExactly(2, 2, 2);
        fetch(a, ALL + "/" + id).andExpect(status().isOk());
        fetch(raiser, MINE + "/" + id).andExpect(status().isOk());
        assertThat(List.of(unread(a), unread(second), unread(raiser))).containsExactly(1, 2, 1);
        fetch(second, MINE + "/" + id).andExpect(status().isForbidden());
        fetch(raiser, MINE + "/" + a.member().getId()).andExpect(status().isNotFound());
        assertThat(List.of(unread(a), unread(second), unread(raiser))).containsExactly(1, 2, 1);
        clock.advance(Duration.ofHours(9));
        process(a);
        assertThat(pushes(raiser)).as("the one he has not opened").hasSize(1).first().asString().startsWith("Complaint " + number(other));
        assertThat(pushes(a)).hasSize(1);
        assertThat(pushes(second)).hasSize(2);
    }
}
