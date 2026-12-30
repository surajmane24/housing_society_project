package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.time.BusinessTime;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** US-9: what the raiser answers. The hidden steps of the committee in between: {@code ComplaintHiddenStepsIT}. */
class ComplaintRaiserStepsIT extends ComplaintApiSupport {

    private static final Map<String, Object[]> STEPS = new LinkedHashMap<>();

    static {
        STEPS.put("confirm", new Object[0]);
        STEPS.put("not-solved", new Object[] {"reason", "It stops again"});
        STEPS.put("withdraw", new Object[0]);
        STEPS.put("rating", new Object[] {"stars", 4});
    }

    LoggedIn handler;
    LoggedIn raiser;
    UUID flat;

    @BeforeEach
    void people() {
        handler = handler();
        raiser = person(handler, "Ramesh Kulkarni", Role.OWNER);
        flat = flat(handler);
        link(raiser, flat, "OWNER", null);
    }

    private UUID in(String status) {
        return complaint(raiser, flat, state(status));
    }

    /** What he may read last is what "last update" says, in the view and in the list. */
    private void lastUpdateIsTheLastLine(UUID id) throws Exception {
        List<String> moments = read(fetch(raiser, MINE + "/" + id), "$.timeline[*].at");
        assertThat(ComplaintRaiserStepsIT.<String>read(fetch(raiser, MINE + "/" + id), "$.lastUpdateAt")).isEqualTo(moments.getLast());
        assertThat(at(row(id).get("last_public_at"))).isEqualTo(Instant.parse(moments.getLast()));
    }

    /** AC-9.2, with the rating and without. */
    @Test
    void yesItIsSolved() throws Exception {
        UUID plain = in("RESOLVED");
        Map<String, Object> view = read(answered(raiser, plain, "confirm"), "$");
        assertThat(view).containsEntry("status", "CLOSED").containsEntry("closedHow", "CONFIRMED").containsEntry("statusVersion", 3);
        assertThat(view.get("rating")).isNull();
        assertThat(view.get("closedAt")).isEqualTo(view.get("lastUpdateAt"));
        assertThat(kinds(plain)).containsExactly("CONFIRMED");
        lastUpdateIsTheLastLine(plain);

        UUID rated = in("RESOLVED");
        ResultActions answer = answered(raiser, rated, "confirm", "rating", Map.of("stars", 5, "text", " Quick work\r\nthank you "));
        assertThat(ComplaintRaiserStepsIT.<Integer>read(answer, "$.rating.stars")).isEqualTo(5);
        assertThat(ComplaintRaiserStepsIT.<String>read(answer, "$.rating.text")).isEqualTo("Quick work\nthank you");
        assertThat(ComplaintRaiserStepsIT.<List<String>>read(answer, "$.timeline[*].kind")).containsExactly("CONFIRMED", "RATED");
        assertThat(ComplaintRaiserStepsIT.<Boolean>read(answer, "$.actions.rate")).isFalse();
        lastUpdateIsTheLastLine(rated);

        UUID wrong = in("RESOLVED");
        invalid(answer(raiser, wrong, "confirm", "rating", Map.of("stars", 6, "text", "x".repeat(501)), "statusVersion", null), "rating.stars", "rating.text", "statusVersion");
        invalid(answer(raiser, wrong, "confirm", "rating", Map.of()), "rating.stars");
        assertThat(row(wrong)).as("a wrong rating confirms nothing").containsEntry("status", "RESOLVED");
    }

    /** AC-9.3: twice; the assignee stays; a reopening of the committee does not count, but is counted in "reopened n times". */
    @Test
    void noItIsNotSolved() throws Exception {
        UUID id = in("RESOLVED");
        db.update("update complaint set assignee_member_id = ?, assigned_by_member_id = ?, assigned_at = now() where id = ?", handler.member().getId(), handler.member().getId(), id);
        List<Integer> versions = new ArrayList<>(List.of((int) statusVersion(id)));
        done(handler, id, "reopen", "reason", "Wrong lift");
        versions.add((int) statusVersion(id));
        for (int i = 1; i <= 2; i++) {
            done(handler, id, "resolve", "note", "Repaired");
            versions.add(read(fetch(raiser, MINE + "/" + id), "$.statusVersion"));
            ResultActions no = answered(raiser, id, "not-solved", "reason", " Still stops, day " + i + " ");
            versions.add(read(no, "$.statusVersion"));
            assertThat(ComplaintRaiserStepsIT.<String>read(no, "$.status")).isEqualTo("IN_PROGRESS");
            assertThat(ComplaintRaiserStepsIT.<Integer>read(no, "$.reopenedTimes")).isEqualTo(i + 1);
            assertThat(ComplaintRaiserStepsIT.<List<String>>read(no, "$.timeline[*].text")).endsWith("Still stops, day " + i);
            assertThat(row(id)).containsEntry("raiser_reopen_count", i).containsEntry("assignee_member_id", handler.member().getId()).containsEntry("resolved_at", null);
            assertThat(at(row(id).get("solve_by"))).as("AC-13.5").isEqualTo(today().plusDays(2).atTime(LocalTime.of(20, 0)).atZone(BusinessTime.ASIA_KOLKATA).toInstant());
            lastUpdateIsTheLastLine(id);
        }
        assertThat(versions).as("each reopening, whoever did it, leaves the raiser a higher number").containsExactly(2, 3, 4, 5, 6, 7);
        done(handler, id, "resolve", "note", "Repaired");
        assertThat(ComplaintRaiserStepsIT.<Boolean>read(fetch(raiser, MINE + "/" + id), "$.actions.notSolved")).isFalse();
        ResultActions third = refused(answer(raiser, id, "not-solved", "reason", "Still stops"), 409, "COMPLAINT_REOPEN_LIMIT");
        assertThat(ComplaintRaiserStepsIT.<String>read(third, "$.detail"))
                .isEqualTo("You have reopened this complaint twice. If the problem is still there, raise a new complaint and name C-" + row(id).get("number") + ".");
        assertThat(row(id)).containsEntry("status", "RESOLVED").containsEntry("raiser_reopen_count", 2);
        done(handler, id, "reopen", "reason", "The committee still can");
        for (String bad : new String[] {null, " 1234 ", "x\u00a0\u00a0\u00a0\u00a0", "x\u200b\u200b\u200b\u200b", "x".repeat(501), "two\nlines", "bell\u0007 rings"}) {
            invalid(answer(raiser, in("RESOLVED"), "not-solved", "reason", bad), "reason");
        }
    }

    /** AC-9.4. */
    @Test
    void withdraw() throws Exception {
        for (String status : List.of("OPEN", "IN_PROGRESS")) {
            for (String reason : new String[] {"It works again", " ", "\u200b\u00a0\ufeff", null}) {
                UUID id = in(status);
                Map<String, Object> view = read(answered(raiser, id, "withdraw", "reason", reason), "$");
                assertThat(view).containsEntry("status", "CLOSED").containsEntry("closedHow", "WITHDRAWN").containsEntry("statusVersion", 3);
                assertThat(db.queryForObject("select text from complaint_entry where complaint_id = ?", String.class, id)).isEqualTo("It works again".equals(reason) ? reason : null);
                lastUpdateIsTheLastLine(id);
            }
        }
        invalid(answer(raiser, in("OPEN"), "withdraw", "reason", "x".repeat(201), "statusVersion", -1), "reason", "statusVersion");
    }

    /** AC-9.7, AC-8.6. */
    @Test
    void whatIsNotPossible() throws Exception {
        Map<String, List<String>> possible = Map.of("confirm", List.of("RESOLVED"), "not-solved", List.of("RESOLVED"), "withdraw", List.of("OPEN", "IN_PROGRESS"));
        for (var p : possible.entrySet()) {
            for (String status : STATUSES) {
                if (!p.getValue().contains(status)) {
                    UUID id = in(status);
                    Map<String, Object> before = row(id);
                    ResultActions answer = refused(answer(raiser, id, p.getKey(), STEPS.get(p.getKey())), 409, "COMPLAINT_STEP_NOT_POSSIBLE");
                    assertThat(ComplaintRaiserStepsIT.<String>read(answer, "$.complaintStatus")).isEqualTo(status);
                    assertThat(row(id)).isEqualTo(before);
                    assertThat(kinds(id)).isEmpty();
                }
            }
        }
    }

    /** Design 0.7: every change of status between his reading and his answer refuses him, also one that leads back to the same status. */
    @Test
    void anOldPage() throws Exception {
        UUID id = in("OPEN");
        done(handler, id, "start");
        refused(answer(raiser, id, "withdraw", "statusVersion", 0), 409, "COMPLAINT_CHANGED");
        done(handler, id, "resolve", "note", "Repaired");
        refused(answer(raiser, id, "withdraw", "statusVersion", 1), 409, "COMPLAINT_CHANGED");
        Object firstPage = ComplaintRaiserStepsIT.<Integer>read(fetch(raiser, MINE + "/" + id), "$.statusVersion");
        done(handler, id, "reopen", "reason", "Wrong lift");
        done(handler, id, "resolve", "note", "Another note he has not read");
        for (String step : List.of("confirm", "not-solved")) {
            ResultActions answer = refused(step(raiser, MINE, id, step, UUID.randomUUID(), with(Map.of("statusVersion", firstPage), STEPS.get(step))), 409, "COMPLAINT_CHANGED");
            assertThat(ComplaintRaiserStepsIT.<String>read(answer, "$.detail")).isEqualTo("This complaint was changed by someone else. Please open it again.");
        }
        assertThat(row(id)).containsEntry("status", "RESOLVED");
        answered(raiser, id, "confirm");
    }

    /** The number of the handlers is not his: it is never accepted in its place. */
    @Test
    void theNumberOfTheHandlersIsNoAnswer() throws Exception {
        for (String step : List.of("confirm", "not-solved", "withdraw")) {
            UUID id = in(step.equals("withdraw") ? "OPEN" : "RESOLVED");
            invalid(step(raiser, MINE, id, step, UUID.randomUUID(), with(Map.of("stateVersion", stateVersion(id)), STEPS.get(step))), "statusVersion");
        }
    }

    /** Trap 17: his step changes the number of the handlers too, so a handler with an old page overwrites nothing. */
    @Test
    void hisStepIsNoticedByTheHandlers() throws Exception {
        for (String step : List.of("confirm", "not-solved", "withdraw")) {
            UUID id = in(step.equals("withdraw") ? "OPEN" : "RESOLVED");
            long read = stateVersion(id);
            answered(raiser, id, step, STEPS.get(step));
            assertThat(stateVersion(id)).as(step).isEqualTo(read + 1);
            refused(act(handler, id, "resolve", "note", "Repaired", "stateVersion", read), 409, "COMPLAINT_CHANGED");
            refused(act(handler, id, "reopen", "reason", "Wrong lift", "stateVersion", read), 409, "COMPLAINT_CHANGED");
        }
    }

    /** AC-9.8. */
    @Test
    void onlyTheRaiser() throws Exception {
        LoggedIn handlerWithAFlat = person(handler, "Anil Gokhale", Role.COMMITTEE_MEMBER, Role.OWNER);
        link(handlerWithAFlat, flat, "OWNER", null);
        LoggedIn coOwner = person(handler, "Sunita Kulkarni", Role.OWNER);
        link(coOwner, flat, "OWNER", null);
        LoggedIn notLinked = person(handler, "Not linked", Role.OWNER);
        LoggedIn stranger = owner(handler(), "Stranger");
        for (var s : STEPS.entrySet()) {
            UUID id = in(switch (s.getKey()) {
                case "withdraw" -> "OPEN";
                case "rating" -> "CLOSED";
                default -> "RESOLVED";
            });
            Map<String, Object> before = row(id);
            refused(answer(handler, id, s.getKey(), s.getValue()), 403, "FORBIDDEN");
            refused(answer(handlerWithAFlat, id, s.getKey(), s.getValue()), 403, "FORBIDDEN");
            refused(answer(coOwner, id, s.getKey(), s.getValue()), 404, "NOT_FOUND");
            refused(answer(stranger, id, s.getKey(), s.getValue()), 404, "NOT_FOUND");
            refused(answer(notLinked, id, s.getKey(), s.getValue()), 403, "COMPLAINTS_NOT_LINKED");
            refused(answer(notLinked, id, s.getKey()), 403, "COMPLAINTS_NOT_LINKED");
            assertThat(row(id)).isEqualTo(before);
        }
        // the raiser himself, after he left the flat
        UUID mine = in("RESOLVED");
        link(raiser, flat(handler), "OWNER", null);
        moveOut(raiser, flat);
        refused(answer(raiser, mine, "confirm"), 404, "NOT_FOUND");
    }

    /** R-7: he uses the number of his handler view, at the address of the raiser. */
    @Test
    void aHandlerWhoIsTheRaiser() throws Exception {
        LoggedIn both = person(handler, "Anil Gokhale", Role.COMMITTEE_MEMBER, Role.OWNER);
        link(both, flat(handler), "OWNER", null);
        UUID id = complaint(both, null);
        done(both, id, "assignee", "memberId", both.member().getId());
        done(both, id, "resolve", "note", "Repaired by myself");
        Map<String, Object> view = read(fetch(both, ALL + "/" + id), "$");
        assertThat(view).containsEntry("stateVersion", 2).containsEntry("statusVersion", 2);
        done(both, id, "work-given-to", "text", "Vikas");
        assertThat(content(answer(both, id, "confirm", "statusVersion", view.get("statusVersion")).andExpect(status().isOk()))).doesNotContain("stateVersion", "Vikas", "Gokhale");
    }

    /** The same request twice, and a key that was used for something else. */
    @Test
    void keys() throws Exception {
        for (var s : STEPS.entrySet()) {
            UUID id = in(switch (s.getKey()) {
                case "withdraw" -> "OPEN";
                case "rating" -> "CLOSED";
                default -> "RESOLVED";
            });
            UUID key = UUID.randomUUID();
            Map<String, Object> body = with(Map.of("statusVersion", statusVersion(id)), s.getValue());
            String first = content(step(raiser, MINE, id, s.getKey(), key, body).andExpect(status().isOk()));
            assertThat(content(step(raiser, MINE, id, s.getKey(), key, body).andExpect(status().isOk()))).as(s.getKey()).isEqualTo(first);
            assertThat(kinds(id)).hasSize(1);
            refused(step(raiser, MINE, in("OPEN"), "withdraw", key, Map.of("statusVersion", 0)), 409, "COMPLAINT_ALREADY_SAVED");
        }
        UUID id = in("RESOLVED");
        UUID key = UUID.randomUUID();
        step(raiser, MINE, id, "confirm", key, Map.of("statusVersion", 2)).andExpect(status().isOk());
        refused(step(raiser, MINE, id, "confirm", key, Map.of("statusVersion", 2, "rating", Map.of("stars", 1))), 409, "COMPLAINT_ALREADY_SAVED");
        invalid(step(raiser, MINE, id, "confirm", "no-uuid", Map.of("statusVersion", 3)), "idempotencyKey");
    }

    private static Callable<String> call(Callable<ResultActions> request) {
        return () -> {
            ResultActions answer = request.call();
            int status = answer.andReturn().getResponse().getStatus();
            return status == 200 ? "200" : status + " " + ComplaintRaiserStepsIT.<String>read(answer, "$.code");
        };
    }

    /** AC-8.7, AC-9.9: whoever comes first, the other one reads that it was changed. */
    @Test
    void atTheSameMomentAsAHandler() throws Exception {
        for (int i = 0; i < 6; i++) {
            UUID open = in("OPEN");
            assertThat(both(call(() -> step(handler, ALL, open, "resolve", UUID.randomUUID(), Map.of("stateVersion", 0, "note", "Repaired"))),
                    call(() -> step(raiser, MINE, open, "withdraw", UUID.randomUUID(), Map.of("statusVersion", 0))))).containsExactlyInAnyOrder("200", "409 COMPLAINT_CHANGED");
            assertThat(kinds(open)).hasSize(1);
            UUID resolved = in("RESOLVED");
            assertThat(both(call(() -> step(handler, ALL, resolved, "reopen", UUID.randomUUID(), Map.of("stateVersion", 0, "reason", "Wrong lift"))),
                    call(() -> step(raiser, MINE, resolved, "confirm", UUID.randomUUID(), Map.of("statusVersion", 2))))).containsExactlyInAnyOrder("200", "409 COMPLAINT_CHANGED");
            assertThat(kinds(resolved)).hasSize(1);
        }
    }

    /** He moves out while his request waits: after the waiting he may not see it any more. */
    @Test
    void heMovesOutWhileHeWaits() throws Exception {
        UUID id = in("RESOLVED");
        link(raiser, flat(handler), "OWNER", null);
        assertThat(whileItWaits(id, call(() -> step(raiser, MINE, id, "confirm", UUID.randomUUID(), Map.of("statusVersion", 2))), () -> moveOut(raiser, flat))).isEqualTo("404 NOT_FOUND");
        assertThat(row(id)).containsEntry("status", "RESOLVED");
    }

    /** AC-9.6 without the job of slice 4: Resolved is Resolved until the job closes it. */
    @Test
    void afterSevenDaysTheAnswerStillCountsUntilTheClosing() throws Exception {
        UUID id = in("RESOLVED");
        clock.advance(Duration.ofDays(7).minusMinutes(1));
        raiser = again(raiser);
        answered(raiser, id, "not-solved", "reason", "Still stops");
    }
}
