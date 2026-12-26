package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** US-7: one responsible person for a complaint. */
class ComplaintAssignIT extends ComplaintApiSupport {

    LoggedIn handler;
    LoggedIn second;
    LoggedIn raiser;
    UUID id;

    @BeforeEach
    void people() {
        handler = person(handler(), "Handler Joshi", Role.COMMITTEE_MEMBER);
        second = person(handler, "Meera Shah", Role.SOCIETY_ADMIN);
        raiser = owner(handler, "Ramesh Kulkarni");
        id = complaint(raiser, null);
    }

    private static UUID member(LoggedIn who) {
        return who.member().getId();
    }

    /** AC-7.1, AC-7.2: to himself, to another, to nobody; every step stays in the history with the names. */
    @Test
    void assignChangeAndUnassign() throws Exception {
        ResultActions first = done(handler, id, "assignee", "memberId", member(handler));
        Map<String, Object> view = read(first, "$");
        assertThat(view).containsEntry("status", "OPEN").containsEntry("assignee", Map.of("memberId", member(handler).toString(), "name", "Handler Joshi")).containsEntry("stateVersion", 1);
        assertThat(view.get("firstAnswerAt")).as("assigning is no answer (AC-13.4)").isNull();

        done(second, id, "assignee", "memberId", member(second));
        assertThat(row(id)).containsEntry("assignee_member_id", member(second)).containsEntry("assigned_by_member_id", member(second));
        ResultActions nobody = done(handler, id, "assignee", "memberId", null);
        assertThat(ComplaintAssignIT.<Map<String, Object>>read(nobody, "$").get("assignee")).isNull();
        assertThat(row(id)).containsEntry("assignee_member_id", null).containsEntry("assigned_by_member_id", null).containsEntry("assigned_at", null).containsEntry("status", "OPEN");
        assertThat(ComplaintAssignIT.<List<String>>read(nobody, "$.timeline[*].kind")).containsExactly("ASSIGNED", "ASSIGNED", "UNASSIGNED");
        assertThat(ComplaintAssignIT.<List<String>>read(nobody, "$.timeline[*].actor.name")).containsExactly("Handler Joshi", "Meera Shah", "Handler Joshi");
        assertThat(ComplaintAssignIT.<List<String>>read(nobody, "$.timeline[*].assignee.name")).containsExactly("Handler Joshi", "Meera Shah");
    }

    /** The same person again is no step: no line, no new version, nothing for the others to read again. */
    @Test
    void whatIsThereAlreadyChangesNothing() throws Exception {
        done(handler, id, "assignee", "memberId", null);
        done(handler, id, "assignee", "memberId", member(second));
        done(handler, id, "assignee", "memberId", member(second));
        done(handler, id, "work-given-to", "text", " ");
        done(handler, id, "category", "category", "LIFT");
        assertThat(kinds(id)).containsExactly("ASSIGNED");
        assertThat(stateVersion(id)).isEqualTo(1);
    }

    /** AC-7.4: one answer for every id that cannot be assigned. */
    @Test
    void whoCannotBeAssigned() throws Exception {
        LoggedIn gone = person(handler, "Gone", Role.COMMITTEE_MEMBER);
        db.update("update society_member set status = 'DEACTIVATED' where id = ?", member(gone));
        Map<String, UUID> wrong = new LinkedHashMap<>();
        wrong.put("a Treasurer", member(person(handler, "Treasurer", Role.TREASURER)));
        wrong.put("the raiser", member(raiser));
        wrong.put("deactivated", member(gone));
        wrong.put("a handler of another society", member(handler()));
        wrong.put("nobody", UUID.randomUUID());
        List<String> answers = new ArrayList<>();
        for (var w : wrong.entrySet()) {
            ResultActions answer = act(handler, id, "assignee", "memberId", w.getValue());
            invalid(answer, "memberId");
            answers.add(ComplaintAssignIT.<List<Object>>read(answer, "$.fieldErrors").toString());
        }
        assertThat(answers).hasSize(5);
        assertThat(Set.copyOf(answers)).hasSize(1);
        assertThat(row(id)).containsEntry("assignee_member_id", null).containsEntry("state_version", 0L);
        assertThat(kinds(id)).isEmpty();
        for (String status : List.of("RESOLVED", "CLOSED")) {
            UUID done = complaint(raiser, null, state(status));
            refused(act(handler, done, "assignee", "memberId", member(handler)), 409, "COMPLAINT_STEP_NOT_POSSIBLE");
            refused(act(handler, done, "assignee", "memberId", null), 409, "COMPLAINT_STEP_NOT_POSSIBLE");
        }
    }

    /** AC-7.5, trap 9: from the next request on, without a job; and he can be taken off. */
    @Test
    void anAssigneeWhoLostTheRole() throws Exception {
        for (String how : List.of("roles = '{TREASURER}'", "status = 'DEACTIVATED'")) {
            LoggedIn gone = person(handler, "Asha Patil", Role.COMMITTEE_MEMBER);
            UUID one = complaint(raiser, null);
            done(handler, one, "assignee", "memberId", member(gone));
            db.update("update society_member set " + how + " where id = ?", member(gone));
            Map<String, Object> view = read(fetch(handler, ALL + "/" + one), "$");
            assertThat(view.get("assignee")).as(how).isNull();
            assertThat(view).containsEntry("wasAssignedTo", "Asha Patil");
            assertThat(ComplaintAssignIT.<List<String>>read(fetch(handler, ALL + "/" + one), "$.timeline[*].assignee.name")).as("the history still names him").containsExactly("Asha Patil");
            assertThat(ComplaintAssignIT.<List<Object>>read(fetch(handler, ALL, "assigned", "NONE"), "$.items[*].id")).as("list and filter").contains(one.toString());
            assertThat(ComplaintAssignIT.<List<Object>>read(fetch(handler, ALL, "assigned", member(gone)), "$.items[*].id")).isEmpty();
            assertThat(ComplaintAssignIT.<Integer>read(fetch(handler, ALL + "/figures"), "$.unassigned")).as("and the number").isEqualTo(ComplaintAssignIT.<Integer>read(fetch(handler, ALL, "assigned", "NONE"), "$.totalItems"));
            view = read(done(handler, one, "assignee", "memberId", null), "$");
            assertThat(view.get("wasAssignedTo")).isNull();
            assertThat(kinds(one)).containsExactly("ASSIGNED", "UNASSIGNED");
        }
    }

    /** AC-7.3: handlers only, while it is not closed; the text is not in the history. */
    @Test
    void workGivenTo() throws Exception {
        Map<String, Object> view = read(done(handler, id, "work-given-to", "text", "  Ramesh, plumber "), "$");
        assertThat(view).containsEntry("workGivenTo", "Ramesh, plumber");
        assertThat(db.queryForMap("select kind, text, reason from complaint_entry where complaint_id = ?", id)).containsEntry("kind", "WORK_GIVEN_CHANGED").containsEntry("text", null)
                .containsEntry("reason", null);
        assertThat(ComplaintAssignIT.<Map<String, Object>>read(done(handler, id, "work-given-to", "text", null), "$").get("workGivenTo")).isNull();
        invalid(act(handler, id, "work-given-to", "text", "x".repeat(81)), "text");
        invalid(act(handler, id, "work-given-to", "text", "two\nlines"), "text");
        invalid(act(handler, id, "work-given-to", "text", "bell\u0007", "stateVersion", null), "text", "stateVersion");
        done(handler, complaint(raiser, null, state("RESOLVED")), "work-given-to", "text", "Vikas");
        refused(act(handler, complaint(raiser, null, state("CLOSED")), "work-given-to", "text", "Vikas"), 409, "COMPLAINT_STEP_NOT_POSSIBLE");
    }
}
