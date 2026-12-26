package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.FaultyObjectStore.Call;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPhotos;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

/** AC-16.5, design 5.6: after every action and every kind of error the log has no text, place, worker, reason, search or name. */
@ExtendWith(OutputCaptureExtension.class)
class ComplaintLogIT extends ComplaintApiSupport {

    private static final String[] SECRETS = {"Titleqq", "Descriptionqq", "Placeqq", "Workerqq", "Commentqq", "Noteqq", "Solutionqq", "Reasonqq", "Ratingqq", "Searchqq", "Categoryqq", "Photoqq", "Contentqq", "Zorander", "Zenobia"};

    @Test
    void theLogSaysNothingAboutAComplaint(CapturedOutput output) throws Exception {
        LoggedIn a = person(handler(), "Zenobia Handler", Role.COMMITTEE_MEMBER);
        LoggedIn raiser = owner(a, "Quentin Zorander");
        LoggedIn stranger = owner(a, "Quentin Other");
        Map<String, Object> form = form(null, "title", "Titleqq", "description", "Descriptionqq of it", "place", "Placeqq");
        UUID key = UUID.randomUUID();
        String id = read(raise(raiser, key, form).andExpect(status().isCreated()), "$.id");
        raise(raiser, key, with(form, "title", "Titleqq two")).andExpect(status().isConflict());
        raise(raiser, with(form, "title", "Titleqq\u202e", "category", "Categoryqq")).andExpect(status().isBadRequest());
        send(raiser, post(MINE).header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Titleqq\", Descriptionqq")).andExpect(status().isBadRequest());

        done(a, id, "work-given-to", "text", "Workerqq");
        act(a, id, "work-given-to", "text", "Workerqq\u0007").andExpect(status().isBadRequest());
        UUID note = UUID.randomUUID();
        step(a, ALL, id, "entries", note, Map.of("text", "Noteqq")).andExpect(status().isCreated());
        step(a, ALL, id, "entries", note, Map.of("text", "Noteqq two")).andExpect(status().isConflict());
        step(raiser, MINE, id, "comments", note, Map.of("text", "Commentqq")).andExpect(status().isConflict());
        step(raiser, MINE, id, "comments", UUID.randomUUID(), Map.of("text", "Commentqq")).andExpect(status().isCreated());
        step(raiser, MINE, id, "comments", UUID.randomUUID(), Map.of("text", "Commentqq", "kind", "NOTE")).andExpect(status().isBadRequest());
        step(stranger, MINE, id, "comments", UUID.randomUUID(), Map.of("text", "Commentqq")).andExpect(status().isNotFound());
        step(raiser, ALL, id, "entries", UUID.randomUUID(), Map.of("text", "Noteqq")).andExpect(status().isForbidden());
        act(a, id, "category", "category", "Categoryqq").andExpect(status().isBadRequest());
        act(a, id, "resolve", "note", "Solutionqq", "stateVersion", 99).andExpect(status().isConflict());
        done(a, id, "resolve", "note", "Solutionqq");
        act(a, id, "resolve", "note", "Solutionqq").andExpect(status().isConflict());
        answered(raiser, id, "not-solved", "reason", "Reasonqq of him");
        done(a, id, "resolve", "note", "Solutionqq");
        done(a, id, "reopen", "reason", "Reasonqq of us");
        done(a, id, "resolve", "note", "Solutionqq");
        db.update("update complaint set raiser_reopen_count = 2 where id = ?::uuid", id);
        answer(raiser, id, "not-solved", "reason", "Reasonqq again").andExpect(status().isConflict());
        answer(raiser, id, "confirm", "rating", Map.of("stars", 9, "text", "Ratingqq")).andExpect(status().isBadRequest());
        answered(raiser, id, "confirm", "rating", Map.of("stars", 1, "text", "Ratingqq"));
        step(raiser, MINE, id, "rating", UUID.randomUUID(), Map.of("stars", 1, "text", "Ratingqq")).andExpect(status().isConflict());
        step(a, ALL, id, "removals", UUID.randomUUID(), Map.of("target", "TITLE", "reason", "Reasonqq of the removal")).andExpect(status().isOk());
        step(a, ALL, id, "removals", UUID.randomUUID(), Map.of("target", "TITLE", "reason", "Reasonqq of the removal")).andExpect(status().isConflict());

        String open = read(raise(raiser, form(null, "title", "Titleqq", "photoIds", List.of(photo(raiser), photo(raiser)))).andExpect(status().isCreated()), "$.id");
        List<String> photos = read(fetch(raiser, MINE + "/" + open), "$.photos[*].id");
        send(raiser, multipart(PHOTOS).file(new MockMultipartFile("file", "Photoqq.jpg", "image/jpeg", "Contentqq".getBytes(StandardCharsets.UTF_8)))).andExpect(status().isUnprocessableContent());
        send(raiser, multipart(PHOTOS).file(new MockMultipartFile("file", "Photoqq.jpg", "image/jpeg", TestPhotos.jpeg(40, 30)))).andExpect(status().isCreated());
        store.failOn(Call.PUT, Call.GET);
        upload(raiser, TestPhotos.jpeg(40, 30)).andExpect(status().isServiceUnavailable());
        download(raiser, MINE, open, photos.get(0)).andExpect(status().isServiceUnavailable());
        store.repair();
        download(stranger, MINE, open, photos.get(0)).andExpect(status().isNotFound());
        download(raiser, MINE, open, a.member().getId()).andExpect(status().isNotFound());
        step(a, ALL, open, "removals", UUID.randomUUID(), Map.of("target", "PHOTO", "targetId", photos.get(0), "reason", "Reasonqq of the removal")).andExpect(status().isOk());
        step(a, ALL, open, "removals", UUID.randomUUID(), Map.of("target", "PHOTO", "targetId", photos.get(0), "reason", "Reasonqq of the removal")).andExpect(status().isConflict());

        for (LoggedIn who : new LoggedIn[] {raiser, a}) {
            String list = who == a ? ALL : MINE;
            fetch(who, list, "q", "Searchqq").andExpect(status().isOk());
            fetch(who, list, "q", "Searchqq\u0000").andExpect(status().isBadRequest());
            fetch(who, list, "q", "Searchqq", "sort", "Searchqq").andExpect(status().isBadRequest());
        }
        fetch(a, ALL, "assigned", "Searchqq").andExpect(status().isBadRequest());
        fetch(a, ALL, "status", "Searchqq").andExpect(status().isBadRequest());
        fetch(a, ALL, "q", "Zorander").andExpect(status().isOk());
        fetch(a, ALL + "/figures").andExpect(status().isOk());
        fetch(a, ALL + "/not-an-id").andExpect(status().isBadRequest());
        // the output of MockMvc for a failed expectation would hold the texts, so nothing may have failed until here
        assertThat(output.getAll()).as("the log was watched").isNotBlank().doesNotContain(SECRETS);
    }
}
