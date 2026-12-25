package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * AC-4.4, AC-10.3, design 0.7: the raiser cannot notice a step he must not see. What he can read is compared byte for byte, before and after the step, so a new
 * field that a hidden step moves fails here too.
 */
class ComplaintHiddenStepsIT extends ComplaintApiSupport {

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
        done(handler, id, "category", "category", "BUILDING_REPAIRS");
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
        answer(raiser, id, "not-solved", "statusVersion", read, "reason", "Still stops").andExpect(status().isOk());
        done(handler, id, "resolve", "note", "Repaired again");
        read = hisView().get("statusVersion");
        hidden("work-given-to", "text", "Asha, electrician");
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
