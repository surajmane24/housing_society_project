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
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.ResultActions;

/** F-009 T-17, AC-10.2: photos of comments and notes, and that the raiser never learns of those of a note (AC-4.4, AC-5.11). */
class ComplaintEntryPhotoIT extends ComplaintApiSupport {

    LoggedIn handler;
    LoggedIn raiser;
    String id;

    @BeforeEach
    void aComplaint() throws Exception {
        handler = person(handler(), "Handler Joshi", Role.COMMITTEE_MEMBER);
        raiser = owner(handler, "Ramesh Kulkarni");
        id = read(raise(raiser, form(null, "photoIds", List.of(photo(raiser)))).andExpect(status().isCreated()), "$.id");
    }

    private ResultActions comment(LoggedIn who, Object... photos) throws Exception {
        return step(who, MINE, id, "comments", UUID.randomUUID(), Map.of("text", "Look at this", "photoIds", List.of(photos)));
    }

    private ResultActions entry(String kind, Object... photos) throws Exception {
        return step(handler, ALL, id, "entries", UUID.randomUUID(), Map.of("kind", kind, "text", "Look at this", "photoIds", List.of(photos)));
    }

    /** What two answers say besides the moment and the number of the request. */
    private static String said(ResultActions answer) throws Exception {
        MockHttpServletResponse r = answer.andReturn().getResponse();
        Map<String, Object> body = new java.util.TreeMap<>(ComplaintEntryPhotoIT.<Map<String, Object>>read(answer, "$"));
        body.keySet().removeAll(List.of("instance", "requestId", "timestamp"));
        return r.getStatus() + " " + body + " " + new java.util.TreeSet<>(r.getHeaderNames());
    }

    @Test
    void twoPhotosForACommentAndForANote() throws Exception {
        String first = photo(raiser);
        String second = photo(raiser);
        ResultActions mine = comment(raiser, second, first).andExpect(status().isCreated());
        assertThat(ComplaintEntryPhotoIT.<List<String>>read(mine, "$.timeline[-1:].photos[*].id")).containsExactly(second, first);
        String reply = photo(handler);
        String note = photo(handler);
        entry("REPLY", reply).andExpect(status().isCreated());
        ResultActions all = entry("NOTE", note).andExpect(status().isCreated());
        assertThat(ComplaintEntryPhotoIT.<List<String>>read(all, "$.timeline[*].photos[*].id")).containsExactly(second, first, reply, note);
        assertThat(ComplaintEntryPhotoIT.<List<Integer>>read(all, "$.timeline[*].photos[*].place")).containsExactly(1, 2, 1, 1);
        assertThat(ComplaintEntryPhotoIT.<List<Integer>>read(all, "$.timeline[*].photos[*].width")).containsOnly(40);
        assertThat(ComplaintEntryPhotoIT.<List<Boolean>>read(all, "$.timeline[*].photos[*].mine")).containsExactly(false, false, true, true);
        assertThat(ComplaintEntryPhotoIT.<List<Object>>read(all, "$.photos[*]")).hasSize(1);
        assertThat(row(id)).containsEntry("photo_count", 5);
        ResultActions his = fetch(raiser, MINE + "/" + id);
        assertThat(ComplaintEntryPhotoIT.<List<String>>read(his, "$.timeline[*].photos[*].id")).containsExactly(second, first, reply);
        assertThat(ComplaintEntryPhotoIT.<List<Boolean>>read(his, "$.timeline[*].photos[*].mine")).containsExactly(true, true, false);
        assertThat(content(his)).doesNotContain(note, "photoCount");
        // the made names count inside the comment (R-10)
        for (Object[] name : new Object[][] {{first, "2"}, {second, "1"}, {reply, "1"}}) {
            assertThat(download(raiser, MINE, id, name[0]).andExpect(status().isOk()).andReturn().getResponse().getHeader("Content-Disposition")).contains("complaint-C-1-comment-" + name[1] + ".jpg");
        }
        download(handler, ALL, id, note).andExpect(status().isOk());
        assertThat(db.queryForList("select detail::text from audit_log where target_id = ?::uuid and action in ('COMPLAINT_COMMENT_ADDED', 'COMPLAINT_NOTE_ADDED') order by occurred_at", String.class, id))
                .containsExactly("{\"photos\": 2}", "{\"photos\": 1}", "{\"photos\": 1}");
    }

    /** AC-5.11: for the raiser the photo of a note is an id that never existed: the same words, at every address that takes an id of a photo. */
    @Test
    void thePhotoOfANoteDoesNotExistForTheRaiser() throws Exception {
        String note = photo(handler);
        entry("NOTE", note).andExpect(status().isCreated());
        String unknown = UUID.randomUUID().toString();
        store.failOn(com.hsp.common.testsupport.FaultyObjectStore.Call.GET); // it is refused before the storage is asked
        assertThat(said(refused(download(raiser, MINE, id, note), 404, "FILE_NOT_FOUND"))).isEqualTo(said(download(raiser, MINE, id, unknown)));
        store.repair();
        assertThat(said(refused(discard(raiser, note), 404, "FILE_NOT_FOUND"))).isEqualTo(said(discard(raiser, unknown)));
        assertThat(said(refused(comment(raiser, note), 404, "FILE_NOT_FOUND"))).isEqualTo(said(comment(raiser, unknown)));
        assertThat(said(refused(raise(raiser, form(null, "photoIds", List.of(note))), 404, "FILE_NOT_FOUND"))).isEqualTo(said(raise(raiser, form(null, "photoIds", List.of(unknown)))));
        refused(download(raiser, ALL, id, note), 403, "FORBIDDEN");
        // also for a handler who raised it himself, at the address of the raiser
        LoggedIn both = person(handler, "Both", Role.COMMITTEE_MEMBER, Role.OWNER);
        link(both, flat(handler), "OWNER", null);
        String his = read(raise(both, form(null)).andExpect(status().isCreated()), "$.id");
        String ofHisNote = photo(both);
        step(both, ALL, his, "entries", UUID.randomUUID(), Map.of("text", "A note", "photoIds", List.of(ofHisNote))).andExpect(status().isCreated());
        refused(download(both, MINE, his, ofHisNote), 404, "FILE_NOT_FOUND");
        download(both, ALL, his, ofHisNote).andExpect(status().isOk());
        assertThat(fileStatus(note)).isEqualTo("ATTACHED");
    }

    /** AC-10.2, Q27: 15 there at a time, those of notes included, and 2 on one comment. */
    @Test
    void theSixteenthPhoto() throws Exception {
        db.update("update complaint set photo_count = 13 where id = ?::uuid", id);
        invalid(comment(raiser, photo(raiser), photo(raiser), photo(raiser)), "photoIds");
        entry("NOTE", photo(handler)).andExpect(status().isCreated());
        String one = photo(raiser);
        String two = photo(raiser);
        ResultActions refused = refused(comment(raiser, one, two), 409, "COMPLAINT_PHOTO_LIMIT");
        assertThat(ComplaintEntryPhotoIT.<String>read(refused, "$.detail")).isEqualTo("This complaint cannot take more photos.");
        comment(raiser, one).andExpect(status().isCreated());
        refused(comment(raiser, two), 409, "COMPLAINT_PHOTO_LIMIT");
        String mine = photo(handler);
        refused(entry("NOTE", mine), 409, "COMPLAINT_PHOTO_LIMIT");
        refused(entry("REPLY", mine), 409, "COMPLAINT_PHOTO_LIMIT");
        comment(raiser).andExpect(status().isCreated());
        assertThat(row(id)).containsEntry("photo_count", 15).containsEntry("comment_count", 2).containsEntry("note_count", 1);
        assertThat(fileStatus(two)).isEqualTo("PENDING");
    }

    /** Four at the same moment with room for two photos: never a 16th, never a mistake of the database. */
    @Test
    void theLastPlacesAtTheSameMoment() throws Exception {
        db.update("update complaint set photo_count = 13 where id = ?::uuid", id);
        List<Callable<Integer>> calls = new java.util.ArrayList<>();
        for (int i = 0; i < 2; i++) {
            String his = photo(raiser);
            String ours = photo(handler);
            calls.add(() -> comment(raiser, his).andReturn().getResponse().getStatus());
            calls.add(() -> entry("NOTE", ours).andReturn().getResponse().getStatus());
        }
        assertThat(together(calls)).containsExactlyInAnyOrder(201, 201, 409, 409);
        assertThat(row(id)).containsEntry("photo_count", 15);
    }

    /** AC-3.10 for comments and notes; nothing of a refused one is saved. */
    @Test
    void wrongIds() throws Exception {
        String used = db.queryForObject("select id::text from complaint_photo where complaint_id = ?::uuid", String.class, id);
        String ofTheHandler = photo(handler);
        String ofTheRaiser = photo(raiser);
        String good = photo(raiser);
        for (Object wrong : List.of(used, ofTheHandler, photo(handler()), UUID.randomUUID())) {
            refused(comment(raiser, good, wrong), 404, "FILE_NOT_FOUND");
        }
        for (String kind : List.of("NOTE", "REPLY")) {
            refused(entry(kind, ofTheRaiser), 404, "FILE_NOT_FOUND");
            refused(entry(kind, used), 404, "FILE_NOT_FOUND");
            invalid(entry(kind, ofTheHandler, ofTheHandler), "photoIds");
        }
        invalid(comment(raiser, good, good), "photoIds");
        invalid(step(raiser, MINE, id, "comments", UUID.randomUUID(), with(Map.of("text", ""), "photoIds", List.of(good, good))), "text", "photoIds");
        invalid(step(raiser, MINE, id, "comments", UUID.randomUUID(), with(Map.of("text", "Hello?"), "photoIds", Collections.singletonList(null))), "photoIds");
        invalid(step(raiser, MINE, id, "comments", UUID.randomUUID(), Map.of("photoIds", List.of(good))), "text"); // a photo needs a text (AC-10.2)
        assertThat(kinds(id)).containsExactly("RAISED");
        assertThat(row(id)).containsEntry("photo_count", 1).containsEntry("comment_count", 0).containsEntry("note_count", 0);
        assertThat(fileStatus(good)).isEqualTo("PENDING");
    }

    /** AC-10.9: the photos belong to the content of the request. */
    @Test
    void theSameRequestTwice() throws Exception {
        UUID key = UUID.randomUUID();
        Map<String, Object> body = Map.of("text", "Hello?", "photoIds", List.of(photo(raiser)));
        String first = content(step(raiser, MINE, id, "comments", key, body).andExpect(status().isCreated()));
        assertThat(content(step(raiser, MINE, id, "comments", key, body).andExpect(status().isOk()))).isEqualTo(first);
        refused(step(raiser, MINE, id, "comments", key, Map.of("text", "Hello?")), 409, "COMPLAINT_ALREADY_SAVED");
        assertThat(row(id)).containsEntry("photo_count", 2);
    }
}
