package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.storage.internal.FilePurgeJob;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestStorage;
import com.hsp.complaint.service.ComplaintClockJob;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

/** F-009 AC-15.5, D-12: the photos go 12 months after the closing, for real; the texts, the history and the rating stay. */
class ComplaintPhotoRetentionIT extends ComplaintApiSupport {

    @Autowired ComplaintClockJob job;
    @Autowired FilePurgeJob purge;

    LoggedIn handler;
    LoggedIn raiser;
    String id;
    String first;
    String takenAway;
    String ofAComment;
    String ofANote;

    /** Closed at noon in India about a year and two months ago: the file store compares its clock with that of the database, so the end of the test is near today. */
    @BeforeEach
    void aClosedComplaint() throws Exception {
        timeInIndia(today().minusMonths(12), "12:00");
        handler = handler();
        raiser = owner(handler, "Ramesh Kulkarni");
        first = photo(raiser);
        takenAway = photo(raiser);
        id = read(raise(raiser, form(null, "photoIds", List.of(first, takenAway))).andExpect(status().isCreated()), "$.id");
        ofAComment = photo(raiser);
        step(raiser, MINE, id, "comments", UUID.randomUUID(), Map.of("text", "Look at this", "photoIds", List.of(ofAComment))).andExpect(status().isCreated());
        ofANote = photo(handler);
        step(handler, ALL, id, "entries", UUID.randomUUID(), Map.of("text", "He is late with his maintenance", "photoIds", List.of(ofANote))).andExpect(status().isCreated());
        step(handler, ALL, id, "removals", UUID.randomUUID(), Map.of("target", "PHOTO", "targetId", takenAway, "reason", "It shows a neighbour")).andExpect(status().isOk());
        done(handler, id, "resolve", "note", "The motor was replaced.");
        answered(raiser, id, "confirm", "rating", Map.of("stars", 4, "text", "Good work"));
    }

    private void time(int years, int days, String time) {
        timeInIndia(at(row(id).get("closed_at")).atZone(com.hsp.common.time.BusinessTime.ASIA_KOLKATA).toLocalDate().plusYears(years).plusDays(days), time);
        handler = again(handler);
        raiser = again(raiser);
    }

    private void run() {
        job.run(handler.society().getId());
    }

    private String key(String photo) {
        return "files/" + raiser.society().getId() + "/COMPLAINT_PHOTO/" + photo;
    }

    private List<String> places(ResultActions answer) throws Exception {
        return read(answer, "$..photos[*].state");
    }

    @Test
    void twelveMonthsAfterTheClosing() throws Exception {
        assertThat(row(id)).containsEntry("photo_count", 3);
        time(1, -1, "23:58");
        run();
        assertThat(row(id)).as("not a day too early").containsEntry("photo_count", 3);
        download(raiser, MINE, id, first).andExpect(status().isOk());
        String before = content(fetch(raiser, MINE + "/" + id));
        String list = content(fetch(raiser, MINE, "show", "ALL"));
        Map<String, Object> rowBefore = row(id);
        int messages = count("notification_request", handler);

        time(1, 0, "00:05");
        run();
        run();
        Object[] moves = {"photo_count", null, "version", null, "updated_at", null, "updated_by", null};
        assertThat(with(row(id), moves)).as("no number and no date of the raiser moves").isEqualTo(with(rowBefore, moves));
        assertThat(row(id)).containsEntry("photo_count", 0);
        for (LoggedIn who : List.of(raiser, handler)) {
            for (String photo : List.of(first, takenAway, ofAComment, ofANote)) {
                refused(download(who, who == raiser ? MINE : ALL, id, photo), 404, "FILE_NOT_FOUND");
            }
        }
        ResultActions his = fetch(raiser, MINE + "/" + id).andExpect(status().isOk());
        assertThat(places(his)).containsExactly("EXPIRED", "REMOVED", "EXPIRED");
        assertThat(places(fetch(handler, ALL + "/" + id))).containsExactlyInAnyOrder("EXPIRED", "REMOVED", "EXPIRED", "EXPIRED");
        assertThat(content(his)).as("he reads no hint of the note").doesNotContain("PHOTOS_EXPIRED", "removedCount", first, ofAComment, ofANote);
        assertThat(content(fetch(raiser, MINE, "show", "ALL"))).isEqualTo(list);
        his.andExpect(jsonPath("$.description").value("It stops between two floors.")).andExpect(jsonPath("$.rating.stars").value(4)).andExpect(jsonPath("$.rating.text").value("Good work"));
        assertThat(ComplaintPhotoRetentionIT.<List<Object>>read(his, "$.timeline[*].text")).isEqualTo(com.jayway.jsonpath.JsonPath.read(before, "$.timeline[*].text"));

        // one line in the history of the handlers and one audit row, with the number
        assertThat(ComplaintPhotoRetentionIT.<List<Map<String, Object>>>read(fetch(handler, ALL + "/" + id), "$.timeline[?(@.kind == 'PHOTOS_EXPIRED')]")).singleElement()
                .satisfies(e -> assertThat(e).containsEntry("removedCount", 3).containsEntry("actor", null));
        assertThat(db.queryForList("select detail ->> 'photos' from audit_log where target_id = ?::uuid and action = 'COMPLAINT_PHOTOS_EXPIRED'", String.class, id)).containsExactly("3");
        assertThat(count("notification_request", handler)).as("no message").isEqualTo(messages);

        // the bytes
        for (String photo : List.of(first, ofAComment, ofANote)) {
            assertThat(TestStorage.keys(key(photo))).hasSize(1);
        }
        purge.runOnce();
        for (String photo : List.of(first, takenAway, ofAComment, ofANote)) {
            assertThat(TestStorage.keys(key(photo))).isEmpty();
            assertThat(fileStatus(photo)).isEqualTo("PURGED");
        }
    }

    /** What is not closed keeps its photos, however old it is; and so does what was closed later. */
    @Test
    void onlyWhatIsClosedLongEnough() throws Exception {
        UUID later = complaint(raiser, null, state("CLOSED"));
        db.update("update complaint set closed_at = closed_at + interval '1 day' where id = ?", later);
        UUID open = complaint(raiser, null, "first_answer_at", now());
        UUID ofLater = attachedPhoto(raiser, later, null, "ALL");
        UUID ofOpen = attachedPhoto(raiser, open, null, "ALL");
        time(1, 0, "12:01");
        run();
        assertThat(row(id)).containsEntry("photo_count", 0);
        assertThat(fileStatus(ofLater)).isEqualTo("ATTACHED");
        time(1, 1, "12:01");
        run();
        assertThat(fileStatus(ofLater)).isEqualTo("REMOVED");
        time(3, 0, "12:01");
        run();
        assertThat(fileStatus(ofOpen)).isEqualTo("ATTACHED");
        assertThat(row(open)).containsEntry("status", "OPEN").containsEntry("photo_count", 1);
    }
}
