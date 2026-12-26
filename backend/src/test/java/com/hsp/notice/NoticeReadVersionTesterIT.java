package com.hsp.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

/** F-009 B-071 (V26), tests of the tester: which text a person has read is told by the text he was shown, whatever the clocks of the servers say. */
class NoticeReadVersionTesterIT extends NoticeApiSupport {

    private List<String> before(LoggedIn a, String id) throws Exception {
        return read(fetch(a, API + "/" + id + "/reads", "show", "READ_BEFORE_UPDATE").andExpect(status().isOk()), "$.items[*].name");
    }

    private void summary(LoggedIn a, String id, int read, int before) throws Exception {
        fetch(a, API + "/" + id + "/reads/summary").andExpect(jsonPath("$.read").value(read)).andExpect(jsonPath("$.readBeforeUpdate").value(before));
    }

    /** Several changes, people who read some of them, and changes that are no change of the content (F-008 AC-11.3). */
    @Test
    void severalChanges() throws Exception {
        LoggedIn a = manager();
        LoggedIn first = owner(a, "Asha Rao");
        LoggedIn second = owner(a, "Binu Rao");
        LoggedIn last = owner(a, "Chitra Nair");
        String id = published(a, "text", "Text 1");
        open(first, id).andExpect(status().isOk());
        change(a, id, 0, "text", "Text 2").andExpect(status().isOk());
        open(second, id).andExpect(status().isOk());
        assertThat(before(a, id)).containsExactly("Asha Rao");
        change(a, id, 1, "title", "Another title", "text", "Text 2").andExpect(status().isOk());
        open(last, id).andExpect(status().isOk());
        assertThat(before(a, id)).containsExactly("Asha Rao", "Binu Rao");
        summary(a, id, 3, 2);
        // a pin is no change of the content: nobody has to read it again
        pin(a, id, 2).andExpect(status().isOk());
        summary(a, id, 3, 2);
        open(first, id).andExpect(status().isOk());
        open(first, id).andExpect(status().isOk());
        summary(a, id, 3, 1);
        assertThat(db.queryForObject("select count(*) from notice_read where notice_id = ?::uuid", Integer.class, id)).isEqualTo(3);
    }

    /** Two servers whose clocks differ: a person opens the newest text on the one that is behind. By the times alone he would have read the old text for ever. */
    @Test
    void theClockOfTheOtherServerIsBehind() throws Exception {
        LoggedIn a = manager();
        LoggedIn reader = owner(a, "Asha Rao");
        String id = published(a, "text", "Text 1");
        open(reader, id).andExpect(status().isOk());
        change(a, id, 0, "text", "Text 2").andExpect(status().isOk());
        db.update("update notice set content_changed_at = content_changed_at + interval '3 seconds', changed_at = changed_at + interval '3 seconds' where id = ?::uuid", id);
        open(reader, id).andExpect(jsonPath("$.text").value("Text 2"));
        summary(a, id, 1, 0);
        assertThat(before(a, id)).isEmpty();
        clock.advance(Duration.ofSeconds(5));
        change(a, id, 1, "text", "Text 3").andExpect(status().isOk());
        assertThat(before(a, id)).containsExactly("Asha Rao");
    }
}
