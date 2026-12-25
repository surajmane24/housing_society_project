package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** AC-7.6, AC-8.7 to AC-8.9: two requests at the same moment, with real threads. */
class ComplaintStepsRaceIT extends ComplaintApiSupport {

    private static final int ROUNDS = 5;

    LoggedIn handler;
    LoggedIn second;
    LoggedIn raiser;

    @BeforeEach
    void people() {
        handler = handler();
        second = person(handler, "Meera Shah", Role.SOCIETY_ADMIN);
        raiser = owner(handler, "Ramesh Kulkarni");
    }

    /** Status and code of the answer. */
    private static Callable<String> call(Callable<ResultActions> request) {
        return () -> {
            ResultActions answer = request.call();
            int status = answer.andReturn().getResponse().getStatus();
            return status == 200 ? "200" : status + " " + ComplaintStepsRaceIT.<String>read(answer, "$.code");
        };
    }

    private Callable<String> step(LoggedIn who, UUID id, String step, Object... body) {
        return call(() -> step(who, ALL, id, step, UUID.randomUUID(), with(Map.of("stateVersion", 0), body)));
    }

    @Test
    void ofTwoHandlersOneWins() throws Exception {
        for (int i = 0; i < ROUNDS; i++) {
            UUID id = complaint(raiser, null);
            assertThat(both(step(handler, id, "resolve", "note", "By the first"), step(second, id, "resolve", "note", "By the second"))).containsExactlyInAnyOrder("200", "409 COMPLAINT_CHANGED");
            assertThat(kinds(id)).containsExactly("RESOLVED");
            UUID assigned = complaint(raiser, null);
            assertThat(both(step(handler, assigned, "assignee", "memberId", handler.member().getId()), step(second, assigned, "assignee", "memberId", second.member().getId())))
                    .containsExactlyInAnyOrder("200", "409 COMPLAINT_CHANGED");
            assertThat(kinds(assigned)).containsExactly("ASSIGNED");
            assertThat(stateVersion(assigned)).isEqualTo(1);
        }
    }

    @Test
    void oneRequestTenTimesIsOneStep() throws Exception {
        UUID id = complaint(raiser, null);
        UUID key = UUID.randomUUID();
        assertThat(together(Collections.nCopies(10, call(() -> step(handler, ALL, id, "start", key, Map.of("stateVersion", 0)))))).containsOnly("200");
        assertThat(kinds(id)).containsExactly("STARTED");
        assertThat(stateVersion(id)).isEqualTo(1);
    }

    /** Trap 19: the rows of two complaints do not wait for each other, so here the unique index has the last word, and it is no 500. */
    @Test
    void oneKeyForTwoComplaintsAtTheSameMoment() throws Exception {
        for (int i = 0; i < ROUNDS; i++) {
            UUID a = complaint(raiser, null);
            UUID b = complaint(raiser, null);
            UUID key = UUID.randomUUID();
            Map<String, Object> body = Map.of("stateVersion", 0);
            assertThat(both(call(() -> step(handler, ALL, a, "start", key, body)), call(() -> step(handler, ALL, b, "start", key, body)))).containsExactlyInAnyOrder("200", "409 COMPLAINT_ALREADY_SAVED");
            assertThat(kinds(a).size() + kinds(b).size()).isEqualTo(1);
            assertThat(stateVersion(a) + stateVersion(b)).as("nothing of the second step is stored").isEqualTo(1);
        }
    }

    /** AC-8.8: he is asked again after the waiting. */
    @Test
    void aHandlerWhoLosesHisRightWhileHeWaits() throws Exception {
        for (String how : List.of("status = 'DEACTIVATED'", "roles = '{TREASURER}'")) {
            LoggedIn lost = person(handler, "Lost the role", Role.COMMITTEE_MEMBER);
            UUID id = complaint(raiser, null);
            String answer = whileItWaits(id, step(lost, id, "start"), () -> db.update("update society_member set " + how + " where id = ?", lost.member().getId()));
            assertThat(answer).as(how).isEqualTo("403 FORBIDDEN");
            assertThat(kinds(id)).isEmpty();
            assertThat(row(id)).containsEntry("status", "OPEN").containsEntry("state_version", 0L);
        }
    }

    /** AC-8.7, D-8: a comment is no step, so it refuses nobody, whichever of the two comes first. */
    @Test
    void aCommentInTheMiddleOfAStep() throws Exception {
        for (int i = 0; i < ROUNDS; i++) {
            UUID id = complaint(raiser, null);
            assertThat(both(step(handler, id, "resolve", "note", "Repaired"), () -> String.valueOf(step(raiser, MINE, id, "comments", UUID.randomUUID(), Map.of("text", "Hello?")).andReturn().getResponse()
                    .getStatus()))).containsExactlyInAnyOrder("200", "201");
            assertThat(kinds(id)).containsExactlyInAnyOrder("RESOLVED", "COMMENT");
            assertThat(row(id)).containsEntry("comment_count", 1).containsEntry("status", "RESOLVED");
        }
    }

    /** Design 0.7: hiding a step from the raiser does not take the protection of the handlers from each other away. */
    @Test
    void aHandlerNoticesTheHiddenStepOfAnother() throws Exception {
        Object[][] hidden = {{"assignee", "memberId", second.member().getId()}, {"work-given-to", "text", "Vikas"}, {"category", "category", "OTHER"}};
        for (Object[] h : hidden) {
            UUID id = complaint(raiser, null);
            done(second, id, (String) h[0], h[1], h[2]);
            refused(step(handler, ALL, id, "resolve", UUID.randomUUID(), Map.of("stateVersion", 0, "note", "Repaired")), 409, "COMPLAINT_CHANGED");
            step(handler, ALL, id, "resolve", UUID.randomUUID(), Map.of("stateVersion", 1, "note", "Repaired")).andExpect(status().isOk());
        }
    }
}
