package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.complaint.service.ComplaintClockJob;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** F-009 AC-9.5, AC-9.6, AC-9.9: a Resolved complaint nobody answered is closed after 7 times 24 hours, once, also when somebody acts at the same moment. */
class ComplaintAutoCloseIT extends ComplaintMessageSupport {

    private static final Duration WEEK = Duration.ofDays(7);

    @Autowired ComplaintClockJob job;

    LoggedIn handler;
    LoggedIn raiser;

    @BeforeEach
    void people() throws Exception {
        handler = withPhone(handler());
        raiser = residentWithPhone(handler, "Ramesh Kulkarni");
    }

    private String resolved() throws Exception {
        String id = raised(raiser);
        done(handler, id, "resolve", "note", "The motor was replaced.");
        return id;
    }

    private void later(Duration time) {
        clock.advance(time);
        handler = again(handler);
        raiser = again(raiser);
    }

    private void run() {
        job.run(handler.society().getId());
    }

    private int closings(Object id) {
        return (int) kinds(id).stream().filter(k -> k.equals("AUTO_CLOSED")).count();
    }

    @Test
    void oneMinuteBeforeAndAfterTheEnd() throws Exception {
        String waits = resolved();
        String reopened = resolved();
        process(handler);
        Map<String, Object> before = row(waits);
        later(WEEK.minusMinutes(1));
        run();
        assertThat(row(waits)).as("nothing at all").isEqualTo(before);
        answered(raiser, reopened, "not-solved", "reason", "Still stops");
        later(Duration.ofMinutes(1).plusSeconds(1));
        run();
        assertThat(row(reopened)).containsEntry("status", "IN_PROGRESS");
        Map<String, Object> after = row(waits);
        assertThat(after).containsEntry("status", "CLOSED").containsEntry("closed_how", "AUTO").containsEntry("state_version", (long) before.get("state_version") + 1)
                .containsEntry("resolved_at", before.get("resolved_at"));
        assertThat(after.get("last_public_at")).isEqualTo(after.get("closed_at"));
        assertThat(at(after.get("closed_at"))).isAfter(at(before.get("resolved_at")).plus(WEEK));
        refused(answer(raiser, waits, "not-solved", "reason", "Still stops"), 409, "COMPLAINT_STEP_NOT_POSSIBLE");
        refused(answer(raiser, waits, "not-solved", "reason", "Still stops", "statusVersion", 2), 409, "COMPLAINT_CHANGED");
        refused(act(handler, waits, "reopen", "reason", "The wrong lift"), 409, "COMPLAINT_STEP_NOT_POSSIBLE");

        process(handler);
        assertThat(inbox(raiser)).last().isEqualTo("Complaint " + number(waits) + ": closed");
        assertThat(pushes(raiser)).last().isEqualTo("Complaint " + number(waits) + ": closed | Open the complaint to read it.");
        assertThat(inbox(handler)).as("no message for the committee").noneMatch(t -> t.endsWith(": closed"));
        List<Map<String, Object>> timeline = read(fetch(raiser, MINE + "/" + waits).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CLOSED")), "$.timeline");
        assertThat(timeline.getLast()).containsEntry("kind", "AUTO_CLOSED").containsEntry("at", ComplaintAutoCloseIT.<String>read(fetch(raiser, MINE + "/" + waits), "$.lastUpdateAt"));
        assertThat(db.queryForMap("select actor_member_id is null as nobody, actor_side, audience from complaint_entry where complaint_id = ?::uuid and kind = 'AUTO_CLOSED'", waits))
                .isEqualTo(Map.of("nobody", true, "actor_side", "SYSTEM", "audience", "ALL"));
        assertThat(db.queryForObject("select count(*) from audit_log where action = 'COMPLAINT_AUTO_CLOSED' and target_id = ?::uuid", Integer.class, waits)).isEqualTo(1);
        step(raiser, MINE, waits, "rating", UUID.randomUUID(), Map.of("stars", 4)).andExpect(status().isOk());

        run();
        assertThat(closings(waits)).isEqualTo(1);
    }

    /** AC-9.5: also for somebody who lives there no more, or has no access at all; he gets no message. */
    @Test
    void theRaiserIsGone() throws Exception {
        LoggedIn left = withPhone(person(handler, "Left", Role.OWNER));
        UUID flat = flat(handler);
        link(left, flat, "OWNER", null);
        LoggedIn off = residentWithPhone(handler, "Off");
        UUID a = complaint(left, flat, state("RESOLVED"));
        UUID b = complaint(off, null, state("RESOLVED"));
        moveOut(left, flat);
        deactivate(off);
        later(WEEK.plusMinutes(1));
        run();
        process(handler);
        for (UUID id : List.of(a, b)) {
            assertThat(row(id)).containsEntry("status", "CLOSED");
        }
        assertThat(inbox(left)).isEmpty();
        assertThat(inbox(off)).isEmpty();
    }

    /** AC-9.9: the raiser's request has the row, so the job leaves it alone and the raiser wins. */
    @Test
    void whoHoldsTheRowWins() throws Exception {
        String id = resolved();
        later(WEEK.plusMinutes(1));
        int answer = whileItWaits(id, () -> answer(raiser, id, "confirm").andReturn().getResponse().getStatus(), this::run);
        assertThat(answer).isEqualTo(200);
        run();
        assertThat(row(id)).containsEntry("closed_how", "CONFIRMED");
        assertThat(kinds(id)).containsExactly("RAISED", "RESOLVED", "CONFIRMED");
    }

    /** AC-9.9: whoever comes first; one final state, one line in the history, and the other one reads "changed by someone else". */
    @Test
    void atTheSameMoment() throws Exception {
        for (int i = 0; i < 12; i++) {
            LoggedIn other = owner(handler, "Resident " + i);
            UUID id = complaint(other, null, "status", "RESOLVED", "resolved_at", now().minus(WEEK).minusSeconds(1), "raised_at", now().minus(Duration.ofDays(9)), "solve_from",
                    now().minus(Duration.ofDays(9)), "answer_by", now().minus(Duration.ofDays(8)), "solve_by", now().minus(Duration.ofDays(7)), "last_public_at", now().minus(WEEK));
            boolean confirm = i % 2 == 0;
            Callable<Integer> person = () -> (confirm ? answer(other, id, "confirm") : act(handler, id, "reopen", "reason", "The wrong lift")).andReturn().getResponse().getStatus();
            Callable<Integer> clockJob = () -> {
                run();
                return 0;
            };
            int answer = both(person, clockJob).getFirst();
            String won = confirm ? "CONFIRMED" : "REOPENED_BY_HANDLER";
            assertThat(answer).isIn(200, 409);
            assertThat(kinds(id)).containsExactly(answer == 200 ? won : "AUTO_CLOSED");
            assertThat(row(id)).containsEntry("status", answer == 200 && !confirm ? "IN_PROGRESS" : "CLOSED").containsEntry("state_version", 1L);
            assertThat(requests(handler, "COMPLAINT_STATUS_CHANGED")).as("a message for each, but none for a confirmation").isEqualTo(messages += answer == 200 && confirm ? 0 : 1);
        }
    }

    private int messages;

    /** A resolution of the second round counts from its own moment. */
    @Test
    void eachRoundHasItsOwnWeek() throws Exception {
        String id = resolved();
        later(Duration.ofDays(6));
        answered(raiser, id, "not-solved", "reason", "Still stops");
        done(handler, id, "resolve", "note", "Repaired again");
        Instant second = at(row(id).get("resolved_at"));
        later(Duration.ofDays(6));
        run();
        assertThat(row(id)).containsEntry("status", "RESOLVED").containsEntry("resolved_at", java.sql.Timestamp.from(second));
        later(Duration.ofDays(1).plusSeconds(1));
        run();
        assertThat(row(id)).containsEntry("status", "CLOSED");
    }
}
