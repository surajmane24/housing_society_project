package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.time.BusinessTime;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** AC-13.4 to AC-13.6: what the steps do to the target times, with the clock in India. */
class ComplaintTargetsIT extends ComplaintApiSupport {

    LoggedIn handler;
    LoggedIn raiser;
    LocalDate day;

    @BeforeEach
    void people() {
        handler = handler();
        raiser = owner(handler, "Ramesh Kulkarni");
        day = today().plusDays(1);
    }

    private static Instant india(LocalDate day, String time) {
        return day.atTime(LocalTime.parse(time)).atZone(BusinessTime.ASIA_KOLKATA).toInstant();
    }

    private void moment(LocalDate on, String time) {
        timeInIndia(on, time);
        handler = again(handler);
        raiser = again(raiser);
    }

    /** A complaint about the lift: 4 hours, 2 days. */
    private String raisedAt(String time) throws Exception {
        moment(day, time);
        return read(raise(raiser, form(null)).andExpect(status().isCreated()), "$.id");
    }

    private Instant column(String id, String name) {
        Object value = row(id).get(name);
        return value == null ? null : at(value);
    }

    private Map<String, Object> view(String id) throws Exception {
        return read(fetch(handler, ALL + "/" + id), "$");
    }

    /** AC-13.4. */
    @Test
    void theFirstAnswer() throws Exception {
        String id = raisedAt("09:00");
        done(handler, id, "assignee", "memberId", handler.member().getId());
        done(handler, id, "work-given-to", "text", "Vikas");
        done(handler, id, "category", "category", "ELECTRICITY");
        assertThat(column(id, "first_answer_at")).as("none of these is an answer").isNull();
        assertThat(view(id).get("answerMet")).isNull();
        moment(day, "12:59");
        done(handler, id, "start");
        Instant first = column(id, "first_answer_at");
        assertThat(first).isBetween(india(day, "12:59"), india(day, "13:00"));
        assertThat(view(id)).containsEntry("answerMet", true);
        moment(day, "15:00");
        done(handler, id, "resolve", "note", "Fixed");
        assertThat(column(id, "first_answer_at")).as("only the first").isEqualTo(first);

        day = day.plusDays(1);
        String late = raisedAt("09:00");
        moment(day, "13:01");
        assertThat(view(late)).containsEntry("answerMet", false);
        done(handler, late, "resolve", "note", "Fixed");
        assertThat(view(late)).containsEntry("answerMet", false);
        assertThat(column(late, "first_answer_at")).isBetween(india(day, "13:01"), india(day, "13:02"));
    }

    /** AC-13.5: met or missed in each round, a new target after each reopening, "Answer by" never again. */
    @Test
    void metMissedAndANewTargetAfterEachReopening() throws Exception {
        String id = raisedAt("21:00");
        Instant answerBy = column(id, "answer_by");
        moment(day.plusDays(2), "19:59");
        done(handler, id, "resolve", "note", "Fixed in time");
        assertThat(column(id, "solve_by")).as("the clock stops").isEqualTo(india(day.plusDays(2), "20:00"));

        moment(day.plusDays(5), "23:30");
        assertThat(view(id)).as("a resolved complaint is never past its target").containsEntry("pastTarget", false);
        done(handler, id, "reopen", "reason", "Wrong lift");
        assertThat(column(id, "solve_from")).isBetween(india(day.plusDays(5), "23:30"), india(day.plusDays(5), "23:31"));
        assertThat(column(id, "solve_by")).isEqualTo(india(day.plusDays(7), "20:00"));
        moment(day.plusDays(7), "20:01");
        assertThat(view(id)).containsEntry("pastTarget", true);
        done(handler, id, "resolve", "note", "Fixed too late");
        assertThat(view(id)).containsEntry("pastTarget", false);
        done(handler, id, "reopen", "reason", "Once more");
        assertThat(column(id, "solve_by")).isEqualTo(india(day.plusDays(9), "20:00"));
        assertThat(column(id, "answer_by")).isEqualTo(answerBy);

        var history = fetch(handler, ALL + "/" + id);
        assertThat(ComplaintTargetsIT.<List<Boolean>>read(history, "$.timeline[?(@.kind == 'RESOLVED')].targetMet")).containsExactly(true, false);
        assertThat(ComplaintTargetsIT.<List<Integer>>read(history, "$.timeline[*].round")).containsExactly(1, 1, 2, 2, 3);
        assertThat(ComplaintTargetsIT.<List<String>>read(history, "$.timeline[?(@.kind == 'REOPENED_BY_HANDLER')].solveBy").stream().map(Instant::parse))
                .containsExactlyElementsOf(Arrays.asList(india(day.plusDays(7), "20:00"), india(day.plusDays(9), "20:00")));
        assertThat(content(fetch(raiser, MINE + "/" + id))).doesNotContain("solveBy", "targetMet", "answerBy", "pastTarget");
    }

    /** AC-13.6: from the raising, or from the last reopening; a target that was met or missed already stays. */
    @Test
    void aNewCategory() throws Exception {
        String id = raisedAt("10:00");
        moment(day.plusDays(1), "09:00");
        done(handler, id, "category", "category", "BUILDING_REPAIRS");
        assertThat(column(id, "answer_by")).as("12 hours of the helpdesk from the raising").isEqualTo(india(day.plusDays(1), "10:00"));
        assertThat(column(id, "solve_by")).isEqualTo(india(day.plusDays(15), "20:00"));
        assertThat(ComplaintTargetsIT.<String>read(fetch(handler, ALL + "/" + id), "$.timeline[1].oldCategory")).isEqualTo("LIFT");
        done(handler, id, "start");
        done(handler, id, "category", "category", "WATER_PLUMBING");
        assertThat(column(id, "answer_by")).as("answered: it stays").isEqualTo(india(day.plusDays(1), "10:00"));
        assertThat(column(id, "solve_by")).isEqualTo(india(day.plusDays(2), "20:00"));
        done(handler, id, "resolve", "note", "Fixed");
        moment(day.plusDays(4), "08:00");
        done(handler, id, "reopen", "reason", "Wrong lift");
        done(handler, id, "category", "category", "CLEANING_GARBAGE");
        assertThat(column(id, "solve_by")).as("3 days from the reopening").isEqualTo(india(day.plusDays(7), "20:00"));
        assertThat(column(id, "answer_by")).isEqualTo(india(day.plusDays(1), "10:00"));
    }
}
