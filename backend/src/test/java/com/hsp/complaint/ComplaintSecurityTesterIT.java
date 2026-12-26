package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** F-009, tests of the security tester: roads to a complaint that lead past its own addresses, and fields nobody may set. */
class ComplaintSecurityTesterIT extends ComplaintMessageSupport {

    private static final String LOG = "/api/v1/notifications";

    LoggedIn handler;
    LoggedIn raiser;
    UUID flat;

    @BeforeEach
    void people() throws Exception {
        handler = handler();
        raiser = person(handler, "Ramesh Kulkarni", Role.OWNER);
        flat = flat(handler);
        link(raiser, flat, "OWNER", null);
    }

    /** AC-5.8, Q2: the message log names the person a message went to, so a Treasurer could read there who raised a complaint. */
    @Test
    void theMessageLogTellsTheTreasurerNothingAboutComplaints() throws Exception {
        LoggedIn admin = admin(handler, "Asha Patil");
        LoggedIn treasurer = person(handler, "Tara Shah", Role.TREASURER);
        String id = raised(raiser);
        reply(handler, id, "We come today");
        process(handler);

        fetch(admin, LOG, "category", "COMPLAINTS").andExpect(status().isOk()).andExpect(jsonPath("$.items[?(@.type == 'COMPLAINT_COMMENT_ADDED')]").isNotEmpty());
        fetch(treasurer, LOG).andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(0));
        fetch(treasurer, LOG, "category", "COMPLAINTS").andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(0));
        for (UUID message : db.queryForList("select id from notification where source_id = ?::uuid", UUID.class, id)) {
            fetch(admin, LOG + "/" + message).andExpect(status().isOk());
            fetch(treasurer, LOG + "/" + message).andExpect(status().isNotFound());
        }
        fetch(handler, LOG).andExpect(status().isForbidden());
        fetch(raiser, LOG).andExpect(status().isForbidden());
    }

    /** Whatever else a form carries is not read: state, people, society, dates and the audience of a text come from the server. */
    @Test
    void fieldsNobodyMaySet() throws Exception {
        Map<String, Object> form = new HashMap<>(form(flat));
        form.putAll(Map.of("id", UUID.randomUUID(), "status", "CLOSED", "closedHow", "CONFIRMED", "societyId", UUID.randomUUID(), "raisedByMemberId", handler.member().getId(),
                "assigneeMemberId", raiser.member().getId(), "raisedAt", "2020-01-01T00:00:00Z", "solveBy", "2090-01-01T00:00:00Z", "ratingStars", 5, "number", 99_999));
        String id = read(raise(raiser, form).andExpect(status().isCreated()), "$.id");
        assertThat(row(id)).containsEntry("status", "OPEN").containsEntry("society_id", raiser.member().getSocietyId()).containsEntry("raised_by_member_id", raiser.member().getId())
                .containsEntry("closed_how", null).containsEntry("assignee_member_id", null).containsEntry("rating_stars", null);
        assertThat(((Number) row(id).get("number")).longValue()).isNotEqualTo(99_999);
        assertThat(at(row(id).get("raised_at"))).isAfter(now().minus(Duration.ofMinutes(5)));
        assertThat(at(row(id).get("solve_by"))).isBefore(now().plus(Duration.ofDays(60)));

        step(handler, ALL, id, "entries", UUID.randomUUID(), Map.of("kind", "NOTE", "text", "Only for us", "audience", "ALL", "by", "RAISER")).andExpect(status().isCreated());
        step(raiser, MINE, id, "comments", UUID.randomUUID(), Map.of("text", "From me", "audience", "HANDLERS", "by", "COMMITTEE", "actorMemberId", handler.member().getId()))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.timeline[-1].by").value("YOU"));
        assertThat(content(fetch(raiser, MINE + "/" + id).andExpect(status().isOk()))).contains("From me").doesNotContain("Only for us", "NOTE");
    }
}
