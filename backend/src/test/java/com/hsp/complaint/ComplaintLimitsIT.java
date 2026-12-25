package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.time.DateText;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** AC-15.1, AC-15.2 (BR-17), with the clock. */
class ComplaintLimitsIT extends ComplaintApiSupport {

    LoggedIn me;

    @BeforeEach
    void aResident() {
        me = owner(handler(), "Ramesh Kulkarni");
    }

    /** Five in any 24 hours: the first makes room again, not midnight. */
    @Test
    void theSixthInADay() throws Exception {
        timeInIndia(today().plusDays(1), "09:00");
        me = again(me);
        Instant first = now();
        raise(me, form(null)).andExpect(status().isCreated());
        clock.advance(Duration.ofHours(3));
        me = again(me);
        for (int i = 0; i < 4; i++) {
            raise(me, form(null)).andExpect(status().isCreated());
        }
        ResultActions sixth = refused(raise(me, form(null)), 429, "COMPLAINT_DAILY_LIMIT");
        Instant nextAt = Instant.parse(read(sixth, "$.nextAt"));
        assertThat(nextAt).isBetween(first.plus(Duration.ofDays(1)), first.plus(Duration.ofDays(1)).plusSeconds(60));
        assertThat(ComplaintLimitsIT.<String>read(sixth, "$.detail")).isEqualTo("You can raise at most 5 complaints in 24 hours. The next one is possible after " + DateText.dateTime(nextAt) + ".");
        assertThat(count("complaint", me)).isEqualTo(5);
        // another person of the society is not touched
        raise(owner(me, "Sunita Rao"), form(null)).andExpect(status().isCreated());

        clock.advance(Duration.between(clock.instant(), nextAt).minusSeconds(30));
        me = again(me);
        refused(raise(me, form(null)), 429, "COMPLAINT_DAILY_LIMIT");
        clock.advance(Duration.ofSeconds(31));
        raise(me, form(null)).andExpect(status().isCreated());
        refused(raise(me, form(null)), 429, "COMPLAINT_DAILY_LIMIT");
    }

    /** Resolved is not closed; a closed one makes room. */
    @Test
    void theEleventhThatIsNotClosed() throws Exception {
        Instant before = now().minus(Duration.ofDays(3));
        UUID one = null;
        for (int i = 0; i < 12; i++) {
            one = complaint(me, null, state(i < 3 ? "CLOSED" : i % 2 == 0 ? "OPEN" : "RESOLVED"));
        }
        db.update("update complaint set raised_at = ? where society_id = ?", Timestamp.from(before), me.society().getId());
        raise(me, form(null)).andExpect(status().isCreated());
        ResultActions eleventh = refused(raise(me, form(null)), 409, "COMPLAINT_OPEN_LIMIT");
        assertThat(ComplaintLimitsIT.<String>read(eleventh, "$.detail"))
                .isEqualTo("You have 10 complaints that are not closed. Wait until one is closed, or add a comment to one of them.");
        db.update("update complaint set status = 'CLOSED', closed_how = 'WITHDRAWN', closed_at = now(), resolved_at = null where id = ?", one);
        raise(me, form(null)).andExpect(status().isCreated());
    }
}
