package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** AC-16.4, BR-19: one row for each thing that is done, with exactly the allowed content. The closing by HSP and the expiry of photos join with their slices. */
class ComplaintAuditIT extends ComplaintApiSupport {

    private static final String[] SECRETS = {"qq", "Quentin", "Zorander"};

    private record Line(String action, LoggedIn by, Map<String, Object> detail) {}

    private final List<Line> expected = new ArrayList<>();

    private void expect(String action, LoggedIn by, Map<String, Object> detail) {
        expected.add(new Line(action, by, detail));
    }

    @Test
    void everyAction() throws Exception {
        LoggedIn a = person(handler(), "Zenobia Handlerqq", Role.COMMITTEE_MEMBER);
        LoggedIn raiser = owner(a, "Quentin Zorander");
        String id = read(raise(raiser, form(null, "title", "Titleqq", "description", "Descriptionqq of it", "place", "Placeqq")).andExpect(status().isCreated()), "$.id");
        expect("COMPLAINT_RAISED", raiser, Map.of("category", "LIFT", "about", "COMMON_AREA", "photos", 0));
        done(a, id, "assignee", "memberId", a.member().getId());
        expect("COMPLAINT_ASSIGNED", a, Map.of("assignee", a.member().getId().toString()));
        done(a, id, "assignee", "memberId", null);
        expect("COMPLAINT_UNASSIGNED", a, null);
        done(a, id, "work-given-to", "text", "Workerqq");
        expect("COMPLAINT_WORK_GIVEN_CHANGED", a, null);
        done(a, id, "category", "category", "PARKING");
        expect("COMPLAINT_CATEGORY_CHANGED", a, Map.of("from", "LIFT", "to", "PARKING"));
        step(raiser, MINE, id, "comments", UUID.randomUUID(), Map.of("text", "Commentqq", "photoIds", List.of(photo(raiser)))).andExpect(status().isCreated());
        expect("COMPLAINT_COMMENT_ADDED", raiser, Map.of("photos", 1));
        step(a, ALL, id, "entries", UUID.randomUUID(), Map.of("kind", "REPLY", "text", "Replyqq")).andExpect(status().isCreated());
        expect("COMPLAINT_COMMENT_ADDED", a, Map.of("photos", 0));
        step(a, ALL, id, "entries", UUID.randomUUID(), Map.of("text", "Noteqq", "photoIds", List.of(photo(a), photo(a)))).andExpect(status().isCreated());
        expect("COMPLAINT_NOTE_ADDED", a, Map.of("photos", 2));
        List<String> photos = db.queryForList("select id::text from complaint_photo where complaint_id = ?::uuid order by created_at, position", String.class, id);
        UUID away = UUID.randomUUID();
        for (int i = 0; i < 2; i++) {
            send(raiser, delete(MINE + "/" + id + "/photos/" + photos.get(0)).header("Idempotency-Key", away)).andExpect(status().isNoContent());
        }
        expect("COMPLAINT_PHOTO_REMOVED", raiser, Map.of("by", "AUTHOR"));
        step(person(a, "Second Handlerqq", Role.COMMITTEE_MEMBER), ALL, id, "removals", UUID.randomUUID(), Map.of("target", "PHOTO", "targetId", photos.get(1))).andExpect(status().isBadRequest());
        step(a, ALL, id, "removals", UUID.randomUUID(), Map.of("target", "PHOTO", "targetId", photos.get(1), "reason", " It shows a neighbour ")).andExpect(status().isOk());
        expect("COMPLAINT_PHOTO_REMOVED", a, Map.of("by", "AUTHOR", "reason", "It shows a neighbour"));
        done(a, id, "start");
        expect("COMPLAINT_STARTED", a, null);
        done(a, id, "resolve", "note", "Solutionqq");
        expect("COMPLAINT_RESOLVED", a, Map.of("round", 1, "targetMet", true));
        answered(raiser, id, "not-solved", "reason", "Reasonqq of him");
        expect("COMPLAINT_REOPENED", raiser, Map.of("by", "RAISER"));
        db.update("update complaint set raised_at = now() - interval '9 days', solve_from = now() - interval '3 days', solve_by = now() - interval '1 hour' where id = ?::uuid", id);
        done(a, id, "resolve", "note", "Solutionqq two");
        expect("COMPLAINT_RESOLVED", a, Map.of("round", 2, "targetMet", false));
        done(a, id, "reopen", "reason", "Reasonqq of us");
        expect("COMPLAINT_REOPENED", a, Map.of("by", "HANDLER"));
        done(a, id, "resolve", "note", "Solutionqq three");
        expect("COMPLAINT_RESOLVED", a, Map.of("round", 3, "targetMet", true));
        answered(raiser, id, "confirm", "rating", Map.of("stars", 1, "text", "Ratingqq"));
        expect("COMPLAINT_CONFIRMED", raiser, null);
        expect("COMPLAINT_RATED", raiser, null);
        UUID key = UUID.randomUUID();
        for (int i = 0; i < 2; i++) {
            step(a, ALL, id, "removals", key, Map.of("target", "DESCRIPTION", "reason", " It names a neighbour ")).andExpect(status().isOk());
        }
        expect("COMPLAINT_TEXT_REMOVED", a, Map.of("kind", "DESCRIPTION", "reason", "It names a neighbour"));

        // what is refused, or changes nothing, is in no row
        refused(act(a, id, "start"), 409, "COMPLAINT_STEP_NOT_POSSIBLE");
        refused(act(a, id, "resolve", "note", "Solutionqq", "stateVersion", 0), 409, "COMPLAINT_CHANGED");
        fetch(a, ALL, "q", "Titleqq").andExpect(status().isOk());

        String other = read(raise(raiser, form(null, "title", "Titleqq")).andExpect(status().isCreated()), "$.id");
        answered(raiser, other, "withdraw", "reason", "Reasonqq to withdraw");

        List<Map<String, Object>> rows = db.queryForList("select action, actor, target_type, target_id::text, detail::text from audit_log where target_id = ?::uuid order by occurred_at, id", id);
        assertThat(rows).extracting(r -> r.get("action")).containsExactlyInAnyOrderElementsOf(expected.stream().map(Line::action).toList());
        for (Line e : expected) {
            assertThat(rows).as(e.toString()).anySatisfy(r -> {
                assertThat(r).containsEntry("action", e.action()).containsEntry("actor", e.by().person().getId().toString()).containsEntry("target_type", "COMPLAINT");
                assertThat(r.get("detail") == null ? null : JsonPath.<Map<String, Object>>read((String) r.get("detail"), "$")).isEqualTo(e.detail());
            });
        }
        List<Map<String, Object>> second = db.queryForList("select action, detail::text from audit_log where target_id = ?::uuid order by occurred_at", other);
        assertThat(second).extracting(r -> r.get("action")).containsExactly("COMPLAINT_RAISED", "COMPLAINT_WITHDRAWN");
        assertThat(second.get(1).get("detail")).isNull();
        String everything = db.queryForList("select * from audit_log where society_id = ?", a.society().getId()).toString();
        assertThat(everything).doesNotContain(SECRETS).doesNotContain("stars");
    }
}
