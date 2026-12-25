package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notification.NotificationTestSupport;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * AC-4.4, AC-10.3, design 0.7: the raiser cannot notice a step he must not see. What he can read is compared byte for byte, before and after the step, so a new
 * field that a hidden step moves fails here too.
 */
class ComplaintHiddenStepsIT extends ComplaintApiSupport {

    @Autowired NotificationTestSupport nts;

    LoggedIn handler;
    LoggedIn second;
    LoggedIn raiser;
    String id;

    @BeforeEach
    void aComplaint() throws Exception {
        handler = handler();
        second = person(handler, "Meera Shah", Role.SOCIETY_ADMIN);
        raiser = owner(handler, "Ramesh Kulkarni");
        id = raised();
    }

    private String raised() throws Exception {
        return read(raise(raiser, form(null)).andExpect(status().isCreated()), "$.id");
    }

    /** "My complaints" and the complaint, as sent. */
    private String everythingHeReads() throws Exception {
        StringBuilder out = new StringBuilder();
        for (String path : List.of(MINE, MINE + "?show=ALL", MINE + "/" + id)) {
            var answer = fetch(raiser, path).andExpect(status().isOk());
            MockHttpServletResponse r = answer.andReturn().getResponse();
            assertThat(r.getHeaderNames()).as("nothing that tells the time or number of the last change").doesNotContain("ETag", "Last-Modified");
            out.append(content(answer)).append('\n');
        }
        return out.toString();
    }

    private Map<String, Object> hisView() throws Exception {
        return read(fetch(raiser, MINE + "/" + id), "$");
    }

    private void lastUpdateIsTheLastLine() throws Exception {
        List<String> moments = read(fetch(raiser, MINE + "/" + id), "$.timeline[*].at");
        assertThat(hisView()).containsEntry("lastUpdateAt", moments.getLast());
        assertThat(ComplaintHiddenStepsIT.<List<String>>read(fetch(raiser, MINE, "show", "ALL"), "$.items[?(@.id == '" + id + "')].lastUpdateAt")).containsExactly(moments.getLast());
    }

    private void hidden(String step, Object... body) throws Exception {
        String before = everythingHeReads();
        long version = stateVersion(id);
        done(handler, id, step, body);
        assertThat(stateVersion(id)).as("the handlers notice %s", step).isEqualTo(version + 1);
        assertThat(everythingHeReads()).as("the raiser does not notice %s %s", step, Arrays.asList(body)).isEqualTo(before);
    }

    @Test
    void assigningAndWorkGivenTo() throws Exception {
        for (String status : List.of("OPEN", "IN_PROGRESS")) {
            hidden("assignee", "memberId", handler.member().getId());
            hidden("assignee", "memberId", second.member().getId());
            hidden("work-given-to", "text", "Vikas, plumber");
            hidden("assignee", "memberId", null);
            hidden("work-given-to", "text", "");
            if (status.equals("OPEN")) {
                done(handler, id, "start");
            }
        }
        done(handler, id, "resolve", "note", "The motor was replaced.");
        hidden("work-given-to", "text", "Vikas, plumber");
    }

    /** The new category is his to see (AC-8.5), and nothing else. */
    @Test
    void aCategoryChangeShowsTheCategoryOnly() throws Exception {
        String before = everythingHeReads();
        done(handler, id, "category", "category", "BUILDING_REPAIRS");
        assertThat(before).contains("\"category\":\"LIFT\"");
        assertThat(everythingHeReads()).isEqualTo(before.replace("\"category\":\"LIFT\"", "\"category\":\"BUILDING_REPAIRS\""));
    }

    private void hiddenSteps() throws Exception {
        hidden("assignee", "memberId", second.member().getId());
        hidden("work-given-to", "text", "Vikas, plumber");
        hidden("assignee", "memberId", null);
        note();
        done(handler, id, "category", "category", "BUILDING_REPAIRS");
    }

    /** Not even the numbers of the handlers move with a note. */
    private void note() throws Exception {
        String before = everythingHeReads();
        step(handler, ALL, id, "entries", UUID.randomUUID(), Map.of("text", "He is late with his maintenance")).andExpect(status().isCreated());
        assertThat(everythingHeReads()).isEqualTo(before);
    }

    /** AC-4.4, AC-5.11: neither that a note has photos, nor how many, nor that one of them was taken away. */
    @Test
    void thePhotosOfANoteAreNotNoticed() throws Exception {
        step(raiser, MINE, id, "comments", UUID.randomUUID(), Map.of("text", "Here", "photoIds", List.of(photo(raiser)))).andExpect(status().isCreated());
        for (String step : List.of("open", "start", "resolve", "confirm")) {
            switch (step) {
                case "start" -> done(handler, id, "start");
                case "resolve" -> done(handler, id, "resolve", "note", "Repaired");
                case "confirm" -> answered(raiser, id, "confirm");
                default -> { }
            }
            String before = everythingHeReads();
            Map<String, Object> rowBefore = row(id);
            List<String> photos = List.of(photo(handler), photo(handler));
            step(handler, ALL, id, "entries", UUID.randomUUID(), Map.of("text", "He is late with his maintenance", "photoIds", photos)).andExpect(status().isCreated());
            assertThat(everythingHeReads()).as("a note with photos, %s", step).isEqualTo(before);
            step(handler, ALL, id, "removals", UUID.randomUUID(), Map.of("target", "PHOTO", "targetId", photos.get(0), "reason", "The wrong flat")).andExpect(status().isOk());
            step(second, ALL, id, "removals", UUID.randomUUID(), Map.of("target", "PHOTO", "targetId", photos.get(1), "reason", "The wrong flat")).andExpect(status().isOk());
            assertThat(everythingHeReads()).as("its photos taken away, %s", step).isEqualTo(before).doesNotContain("photoCount", photos.get(0), photos.get(1));
            Object[] moves = {"note_count", null, "version", null, "updated_at", null, "updated_by", null};
            assertThat(with(row(id), moves)).isEqualTo(with(rowBefore, moves));
        }
    }

    /** AC-10.3, trap 8: in every status. */
    @Test
    void aNoteIsNotNoticed() throws Exception {
        note();
        done(handler, id, "start");
        note();
        done(handler, id, "resolve", "note", "Repaired");
        note();
        answered(raiser, id, "confirm");
        note();
        assertThat(everythingHeReads()).doesNotContain("maintenance", "NOTE", "noteCount", "commentCount");
    }

    /** AC-14.7: they make no message for him, and the messages for the handlers are not in his inbox. */
    @Test
    void hiddenStepsAreNotInHisInbox() throws Exception {
        done(handler, id, "start");
        nts.process(raiser.society().getId());
        fetch(raiser, MINE + "/" + id).andExpect(status().isOk()); // he opened it, so his item is Read
        String before = content(fetch(raiser, "/api/v1/me/inbox-items").andExpect(status().isOk()));
        assertThat(ComplaintHiddenStepsIT.<List<String>>read(fetch(raiser, "/api/v1/me/inbox-items"), "$.items[*].title")).hasSize(1);
        hiddenSteps();
        hidden("assignee", "memberId", second.member().getId());
        nts.process(raiser.society().getId());
        assertThat(content(fetch(raiser, "/api/v1/me/inbox-items"))).isEqualTo(before);
        assertThat(nts.inboxOf(second.member().getId())).as("the assignee was told").extracting(i -> i.get("type")).contains("COMPLAINT_ASSIGNED");
    }

    /** A reply is his, so it is noticed. */
    @Test
    void aReplyIsNoticed() throws Exception {
        note();
        Map<String, Object> before = hisView();
        step(handler, ALL, id, "entries", UUID.randomUUID(), Map.of("kind", "REPLY", "text", "We come tomorrow")).andExpect(status().isCreated());
        assertThat(everythingHeReads()).contains("We come tomorrow");
        assertThat(hisView().get("lastUpdateAt")).isNotEqualTo(before.get("lastUpdateAt"));
        assertThat(hisView().get("statusVersion")).isEqualTo(before.get("statusVersion"));
        lastUpdateIsTheLastLine();
    }

    /** The accepted rest R-8: the button does not depend on the number of notes, so only trying tells him that the complaint is full. */
    @Test
    void theButtonSaysNothingAboutTheNotes() throws Exception {
        db.update("update complaint set note_count = 100 where id = ?::uuid", id);
        assertThat(ComplaintHiddenStepsIT.<Boolean>read(fetch(raiser, MINE + "/" + id), "$.actions.comment")).isTrue();
        refused(step(raiser, MINE, id, "comments", UUID.randomUUID(), Map.of("text", "Hello?")), 409, "COMPLAINT_COMMENT_LIMIT");
    }

    /** With the number he read before all of them: nothing he cannot see refuses him, and so tells him that it happened. */
    @Test
    void hiddenStepsNeverRefuseWithdraw() throws Exception {
        for (boolean started : new boolean[] {false, true}) {
            id = raised();
            if (started) {
                done(handler, id, "start");
            }
            Object read = hisView().get("statusVersion");
            hiddenSteps();
            answer(raiser, id, "withdraw", "statusVersion", read).andExpect(status().isOk());
        }
    }

    @Test
    void hiddenStepsNeverRefuseConfirmAndNotSolved() throws Exception {
        done(handler, id, "resolve", "note", "Repaired");
        Object read = hisView().get("statusVersion");
        hidden("work-given-to", "text", "Vikas, plumber");
        note();
        answer(raiser, id, "not-solved", "statusVersion", read, "reason", "Still stops").andExpect(status().isOk());
        done(handler, id, "resolve", "note", "Repaired again");
        read = hisView().get("statusVersion");
        hidden("work-given-to", "text", "Asha, electrician");
        note();
        answer(raiser, id, "confirm", "statusVersion", read).andExpect(status().isOk());
    }

    /** The other side of the rule: what he may see moves both the number and the date. */
    @Test
    void aStepHeSeesIsNoticed() throws Exception {
        List<Integer> versions = new ArrayList<>(List.of(0));
        List<Instant> updates = new ArrayList<>(List.of(Instant.parse((String) hisView().get("lastUpdateAt"))));
        String[][] steps = {{"start"}, {"resolve", "note", "Repaired"}, {"reopen", "reason", "The wrong lift"}, {"resolve", "note", "Repaired now"}};
        for (String[] s : steps) {
            hidden("work-given-to", "text", "Worker for step " + versions.size());
            done(handler, id, s[0], (Object[]) Arrays.copyOfRange(s, 1, s.length));
            versions.add((Integer) hisView().get("statusVersion"));
            updates.add(Instant.parse((String) hisView().get("lastUpdateAt")));
            lastUpdateIsTheLastLine();
        }
        assertThat(versions).containsExactly(0, 1, 2, 3, 4);
        assertThat(updates).doesNotHaveDuplicates().isSorted();
        assertThat(ComplaintHiddenStepsIT.<List<String>>read(fetch(raiser, MINE + "/" + id), "$.timeline[*].kind")).containsExactly("RAISED", "STARTED", "RESOLVED", "REOPENED_BY_HANDLER", "RESOLVED");
    }
}
