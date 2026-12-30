package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** US-8: the steps of the committee, one after the other; at the same moment: {@code ComplaintStepsRaceIT}. */
class ComplaintStepsIT extends ComplaintApiSupport {

    /** Every step of a handler with a body that is right. */
    private static final Map<String, Object[]> STEPS = new LinkedHashMap<>();

    static {
        STEPS.put("assignee", new Object[0]);
        STEPS.put("work-given-to", new Object[] {"text", "Vikas"});
        STEPS.put("start", new Object[0]);
        STEPS.put("resolve", new Object[] {"note", "Repaired"});
        STEPS.put("reopen", new Object[] {"reason", "The wrong lift"});
        STEPS.put("category", new Object[] {"category", "OTHER"});
    }

    LoggedIn handler;
    LoggedIn raiser;

    @BeforeEach
    void people() {
        handler = person(handler(), "Handler Joshi", Role.COMMITTEE_MEMBER);
        raiser = owner(handler, "Ramesh Kulkarni");
    }

    private UUID in(String status) {
        return complaint(raiser, null, state(status));
    }

    private int entries(Object id) {
        return kinds(id).size();
    }

    /** AC-8.1, 8.2, 8.4: the texts the raiser reads, and "Committee" instead of the name. */
    @Test
    void startResolveReopenResolve() throws Exception {
        UUID id = in("OPEN");
        assertThat(ComplaintStepsIT.<String>read(done(handler, id, "start"), "$.status")).isEqualTo("IN_PROGRESS");
        ResultActions resolved = done(handler, id, "resolve", "note", " The motor was replaced.\r\nPlease test it. ");
        assertThat(ComplaintStepsIT.<String>read(resolved, "$.status")).isEqualTo("RESOLVED");
        assertThat(row(id).get("resolved_at")).isNotNull();
        ResultActions reopened = done(handler, id, "reopen", "reason", "It was the other lift");
        assertThat(ComplaintStepsIT.<String>read(reopened, "$.status")).isEqualTo("IN_PROGRESS");
        assertThat(ComplaintStepsIT.<Integer>read(reopened, "$.reopenedTimes")).isEqualTo(1);
        assertThat(row(id)).containsEntry("resolved_at", null).containsEntry("raiser_reopen_count", 0).containsEntry("round", 2);
        done(handler, id, "resolve", "note", "Now both");

        ResultActions his = fetch(raiser, MINE + "/" + id);
        assertThat(ComplaintStepsIT.<List<String>>read(his, "$.timeline[*].kind")).containsExactly("STARTED", "RESOLVED", "REOPENED_BY_HANDLER", "RESOLVED");
        assertThat(ComplaintStepsIT.<List<String>>read(his, "$.timeline[*].text")).containsExactly(null, "The motor was replaced.\nPlease test it.", "It was the other lift", "Now both");
        assertThat(ComplaintStepsIT.<List<String>>read(his, "$.timeline[*].by")).containsOnly("COMMITTEE");
        assertThat(content(his)).doesNotContain("Joshi").doesNotContain(handler.member().getId().toString());
        assertThat(ComplaintStepsIT.<List<String>>read(fetch(handler, ALL + "/" + id), "$.timeline[*].actor.name")).containsOnly("Handler Joshi");
    }

    /** AC-8.2: without "Start work" before. */
    @Test
    void anOpenComplaintCanBeResolvedAtOnce() throws Exception {
        UUID id = in("OPEN");
        done(handler, id, "resolve", "note", "Fixed");
        assertThat(kinds(id)).containsExactly("RESOLVED");
        assertThat(ComplaintStepsIT.<Boolean>read(fetch(raiser, MINE + "/" + id), "$.actions.confirm")).isTrue();
    }

    /** AC-8.3, BR-7: the bounds of every text, all field errors at once, nothing stored. */
    @Test
    void wrongTextsAndMissingNumbers() throws Exception {
        UUID open = in("OPEN");
        UUID resolved = in("RESOLVED");
        for (String bad : new String[] {null, "", "\u00a0 1234 \u3000", "x\u00a0\u00a0\u00a0\u00a0", "x\u200b\u200b\u200b\u200b", "x".repeat(1001), "bell\u0007 rings", "hidden\u202e text"}) {
            invalid(act(handler, open, "resolve", "note", bad), "note");
        }
        for (String bad : new String[] {null, "1234", "x\u00a0\u00a0\u00a0\u00a0", "x\u200b\u200b\u200b\u200b", "x".repeat(201), "two\nlines", "zero\u200bwidth"}) {
            invalid(act(handler, resolved, "reopen", "reason", bad), "reason");
        }
        for (Object bad : new Object[] {null, "", "BILLS", "lift"}) {
            invalid(act(handler, open, "category", "category", bad), "category");
        }
        for (var s : STEPS.entrySet()) {
            invalid(step(handler, ALL, open, s.getKey(), UUID.randomUUID(), with(Map.of(), s.getValue())), "stateVersion");
        }
        assertThat(entries(open) + entries(resolved)).isZero();
        assertThat(stateVersion(open) + stateVersion(resolved)).isZero();
        done(handler, open, "resolve", "note", "\uD83D\uDE00".repeat(1000));
        done(handler, resolved, "reopen", "reason", "\u200b" + "\u0915".repeat(200) + "\u00a0");
    }

    /** AC-8.6: every step in every status; the text names the status in the language of the caller. */
    @Test
    void whatIsNotPossible() throws Exception {
        Map<String, List<String>> possible = Map.of("assignee", List.of("OPEN", "IN_PROGRESS"), "work-given-to", List.of("OPEN", "IN_PROGRESS", "RESOLVED"), "start", List.of("OPEN"),
                "resolve", List.of("OPEN", "IN_PROGRESS"), "reopen", List.of("RESOLVED"), "category", List.of("OPEN", "IN_PROGRESS"));
        Map<String, String> words = Map.of("OPEN", "Open", "IN_PROGRESS", "In progress", "RESOLVED", "Resolved", "CLOSED", "Closed");
        for (var s : STEPS.entrySet()) {
            for (String status : STATUSES) {
                UUID id = in(status);
                Map<String, Object> before = row(id);
                ResultActions answer = act(handler, id, s.getKey(), s.getValue());
                if (possible.get(s.getKey()).contains(status)) {
                    answer.andExpect(status().isOk());
                    continue;
                }
                refused(answer, 409, "COMPLAINT_STEP_NOT_POSSIBLE");
                assertThat(ComplaintStepsIT.<String>read(answer, "$.detail")).as(s.getKey()).isEqualTo("This is not possible for a complaint that is " + words.get(status) + ".");
                assertThat(ComplaintStepsIT.<String>read(answer, "$.complaintStatus")).isEqualTo(status);
                assertThat(row(id)).isEqualTo(before);
                assertThat(entries(id)).isZero();
            }
        }
        ResultActions hindi = send(handler, post(ALL + "/" + in("CLOSED") + "/start").header("Idempotency-Key", UUID.randomUUID()).header("Accept-Language", "hi").contentType(MediaType.APPLICATION_JSON)
                .content("{\"stateVersion\":0}"));
        assertThat(ComplaintStepsIT.<String>read(hindi, "$.detail")).contains("“बंद”").doesNotContain("CLOSED");
    }

    /** Design 0.7: every step raises the number of the handlers by one; the date of the raiser moves only with what he reads (trap 18). */
    @Test
    void whatEachStepMoves() throws Exception {
        for (var s : STEPS.entrySet()) {
            UUID id = in(s.getKey().equals("reopen") ? "RESOLVED" : "OPEN");
            db.update("update complaint set state_version = 5 where id = ?", id);
            Instant before = at(row(id).get("last_public_at"));
            Object[] body = s.getKey().equals("assignee") ? new Object[] {"memberId", handler.member().getId()} : s.getValue();
            done(handler, id, s.getKey(), body);
            assertThat(stateVersion(id)).as(s.getKey()).isEqualTo(6);
            boolean seen = List.of("start", "resolve", "reopen").contains(s.getKey());
            Instant after = at(row(id).get("last_public_at"));
            assertThat(after.isAfter(before)).as(s.getKey()).isEqualTo(seen);
            assertThat(entries(id)).isEqualTo(1);
            if (seen) {
                assertThat(after).as("the moment of the line").isEqualTo(at(db.queryForObject("select happened_at from complaint_entry where complaint_id = ?", Timestamp.class, id)));
            }
        }
    }

    /** AC-8.7: the number of the page he has open. */
    @Test
    void anOldPage() throws Exception {
        for (var s : STEPS.entrySet()) {
            UUID id = in(s.getKey().equals("reopen") ? "RESOLVED" : "OPEN");
            db.update("update complaint set state_version = 5 where id = ?", id);
            for (int other : new int[] {0, 4, 6}) {
                ResultActions answer = refused(step(handler, ALL, id, s.getKey(), UUID.randomUUID(), with(Map.of("stateVersion", other), s.getValue())), 409, "COMPLAINT_CHANGED");
                assertThat(ComplaintStepsIT.<String>read(answer, "$.detail")).isEqualTo("This complaint was changed by someone else. Please open it again.");
            }
            assertThat(entries(id)).isZero();
        }
    }

    /** AC-8.9: the same request again, with the number it was sent with, which is old by then. */
    @Test
    void theSameRequestTwice() throws Exception {
        for (var s : STEPS.entrySet()) {
            UUID id = in(s.getKey().equals("reopen") ? "RESOLVED" : "OPEN");
            UUID key = UUID.randomUUID();
            Map<String, Object> body = with(Map.of("stateVersion", 0), s.getKey().equals("assignee") ? new Object[] {"memberId", handler.member().getId()} : s.getValue());
            String first = content(step(handler, ALL, id, s.getKey(), key, body).andExpect(status().isOk()));
            Map<String, Object> after = row(id);
            assertThat(content(step(handler, ALL, id, s.getKey(), key, body).andExpect(status().isOk()))).as(s.getKey()).isEqualTo(first);
            assertThat(row(id)).isEqualTo(after);
            assertThat(entries(id)).isEqualTo(1);
        }
    }

    /** A-3: the key is unique in the society; whatever else it was used for is one answer without an id. */
    @Test
    void aKeyThatWasUsedForSomethingElse() throws Exception {
        UUID id = in("OPEN");
        UUID other = in("OPEN");
        UUID key = UUID.randomUUID();
        step(handler, ALL, id, "resolve", key, Map.of("stateVersion", 0, "note", "Repaired")).andExpect(status().isOk());
        LoggedIn second = person(handler, "Meera Shah", Role.SOCIETY_ADMIN);
        String entry = db.queryForObject("select id::text from complaint_entry where complaint_id = ?", String.class, id);
        for (ResultActions answer : List.of(step(handler, ALL, other, "resolve", key, Map.of("stateVersion", 0, "note", "Repaired")),
                step(second, ALL, id, "resolve", key, Map.of("stateVersion", 1, "note", "Repaired")),
                step(handler, ALL, id, "resolve", key, Map.of("stateVersion", 1, "note", "Something else")),
                step(handler, ALL, id, "reopen", key, Map.of("stateVersion", 1, "reason", "Repaired")))) {
            refused(answer, 409, "COMPLAINT_ALREADY_SAVED");
            assertThat(content(answer)).doesNotContain(entry, "Repaired", "RESOLVED");
        }
        assertThat(row(other)).containsEntry("status", "OPEN").containsEntry("state_version", 0L);
        assertThat(entries(id) + entries(other)).isEqualTo(1);
        // in another society the same key is a new one
        LoggedIn elsewhere = handler();
        step(elsewhere, ALL, complaint(owner(elsewhere, "Somebody"), null), "start", key, Map.of("stateVersion", 0)).andExpect(status().isOk());
        invalid(send(handler, post(ALL + "/" + other + "/start").contentType(MediaType.APPLICATION_JSON).content("{\"stateVersion\":0}")), "idempotencyKey");
        invalid(step(handler, ALL, other, "start", "no-uuid", Map.of("stateVersion", 0)), "idempotencyKey");
    }

    /** AC-8.8, AC-6.8: who does no step at all. */
    @Test
    void whoIsNoHandler() throws Exception {
        UUID id = in("OPEN");
        LoggedIn stranger = handler();
        LoggedIn lost = person(handler, "Lost the role", Role.COMMITTEE_MEMBER);
        fetch(lost, ALL + "/" + id).andExpect(status().isOk());
        db.update("update society_member set roles = '{TREASURER}' where id = ?", lost.member().getId());
        LoggedIn gone = person(handler, "Deactivated", Role.COMMITTEE_MEMBER);
        db.update("update society_member set status = 'DEACTIVATED' where id = ?", gone.member().getId());
        for (var s : STEPS.entrySet()) {
            refused(act(raiser, id, s.getKey(), s.getValue()), 403, "FORBIDDEN");
            refused(act(lost, id, s.getKey(), s.getValue()), 403, "FORBIDDEN");
            act(gone, id, s.getKey(), s.getValue()).andExpect(status().isUnauthorized());
            refused(act(stranger, id, s.getKey(), s.getValue()), 404, "NOT_FOUND");
            refused(step(handler, ALL, UUID.randomUUID(), s.getKey(), UUID.randomUUID(), with(Map.of("stateVersion", 0), s.getValue())), 404, "NOT_FOUND");
        }
        assertThat(row(id)).containsEntry("state_version", 0L);
        assertThat(entries(id)).isZero();
    }
}
