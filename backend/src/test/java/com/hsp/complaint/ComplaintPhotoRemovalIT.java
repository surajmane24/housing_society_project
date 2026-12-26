package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.storage.internal.FilePurgeJob;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestStorage;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

/** F-009 T-17: a photo is taken away (R10, H13; AC-11.1, AC-11.3 to AC-11.6, AC-5.12). */
class ComplaintPhotoRemovalIT extends ComplaintApiSupport {

    private static final String REASON = "It shows a neighbour";

    @Autowired FilePurgeJob purge;

    LoggedIn handler;
    LoggedIn raiser;
    String first;
    String second;
    String id;

    @BeforeEach
    void aComplaint() throws Exception {
        handler = person(handler(), "Handler Joshi", Role.COMMITTEE_MEMBER);
        raiser = owner(handler, "Ramesh Kulkarni");
        first = photo(raiser);
        second = photo(raiser);
        id = read(raise(raiser, form(null, "photoIds", List.of(first, second))).andExpect(status().isCreated()), "$.id");
    }

    private ResultActions removeMine(LoggedIn who, Object complaint, Object photo, Object key) throws Exception {
        return send(who, delete(MINE + "/" + complaint + "/photos/" + photo).header("Idempotency-Key", key));
    }

    private ResultActions removeMine(LoggedIn who, Object photo) throws Exception {
        return removeMine(who, id, photo, UUID.randomUUID());
    }

    private ResultActions remove(LoggedIn who, Object photo, String reason) throws Exception {
        return step(who, ALL, id, "removals", UUID.randomUUID(), with(Map.of("target", "PHOTO"), "targetId", photo, "reason", reason));
    }

    private String written(LoggedIn who, String kind, String text) throws Exception {
        String photo = photo(who);
        ResultActions answer = who == raiser ? step(who, MINE, id, "comments", UUID.randomUUID(), Map.of("text", text, "photoIds", List.of(photo)))
                : step(who, ALL, id, "entries", UUID.randomUUID(), Map.of("kind", kind, "text", text, "photoIds", List.of(photo)));
        answer.andExpect(status().isCreated());
        return photo;
    }

    private String his() throws Exception {
        return content(fetch(raiser, MINE, "show", "ALL")) + content(fetch(raiser, MINE + "/" + id));
    }

    private void nothingElseMoved(Map<String, Object> before, int photos) {
        assertThat(with(row(id), "photo_count", null, "version", null, "updated_at", null, "updated_by", null)).isEqualTo(with(before, "photo_count", null, "version", null, "updated_at", null, "updated_by", null));
        assertThat(row(id)).containsEntry("photo_count", photos);
    }

    private List<Map<String, Object>> audit() {
        return db.queryForList("select actor, detail::text as detail from audit_log where target_id = ?::uuid and action = 'COMPLAINT_PHOTO_REMOVED' order by occurred_at", id).stream()
                .map(r -> Map.of("actor", r.get("actor"), "detail", JsonPath.<Object>read((String) r.get("detail"), "$"))).toList();
    }

    private String key(String photo) {
        return "files/" + raiser.society().getId() + "/COMPLAINT_PHOTO/" + photo;
    }

    /** AC-11.3, AC-11.1, AC-5.12, and the bytes. */
    @Test
    void theRaiserTakesHisOwnAwayWithoutAReason() throws Exception {
        String ofAComment = written(raiser, "COMMENT", "Here");
        for (String status : List.of("OPEN", "IN_PROGRESS", "RESOLVED")) {
            db.update("update complaint set status = ?, resolved_at = case when ? = 'RESOLVED' then now() end where id = ?::uuid", status, status, id);
            String photo = switch (status) {
                case "OPEN" -> first;
                case "IN_PROGRESS" -> ofAComment;
                default -> second;
            };
            Map<String, Object> before = row(id);
            String read = his();
            removeMine(raiser, photo).andExpect(status().isNoContent());
            nothingElseMoved(before, ((Number) before.get("photo_count")).intValue() - 1);
            for (ResultActions gone : List.of(download(raiser, MINE, id, photo), download(handler, ALL, id, photo))) {
                refused(gone, 404, "FILE_NOT_FOUND");
            }
            int place = photo.equals(second) ? 2 : 1;
            assertThat(his()).as("its place, and nothing else").isEqualTo(read.replace("{\"id\":\"" + photo + "\",\"place\":" + place + ",\"kind\":\"JPEG\",\"width\":40,\"height\":30,\"state\":\"THERE\"",
                    "{\"id\":null,\"place\":" + place + ",\"kind\":null,\"width\":null,\"height\":null,\"state\":\"REMOVED\"")).isNotEqualTo(read);
            assertThat(TestStorage.keys(key(photo))).hasSize(1);
            purge.runOnce();
            assertThat(TestStorage.keys(key(photo))).as("really deleted").isEmpty();
            assertThat(fileStatus(photo)).isEqualTo("PURGED");
        }
        assertThat(db.queryForList("select actor_side || '|' || audience || '|' || removed_kind || '|' || coalesce(reason, '-') || '|' || (ref_entry_id is not null) from complaint_entry"
                + " where complaint_id = ?::uuid and kind = 'PHOTO_REMOVED' order by happened_at", String.class, id)).containsExactly("RAISER|HANDLERS|PHOTO|-|false", "RAISER|HANDLERS|PHOTO|-|true", "RAISER|HANDLERS|PHOTO|-|false");
        assertThat(db.queryForList("select distinct removed_how from complaint_photo where complaint_id = ?::uuid", String.class, id)).containsExactly("AUTHOR");
        assertThat(audit()).hasSize(3).containsOnly(Map.of("actor", raiser.person().getId().toString(), "detail", Map.of("by", "AUTHOR")));
        // the committee reads who took it away
        assertThat(ComplaintPhotoRemovalIT.<List<String>>read(fetch(handler, ALL + "/" + id), "$.timeline[?(@.kind == 'PHOTO_REMOVED')].actor.name")).containsOnly("Ramesh Kulkarni").hasSize(3);
    }

    /** AC-11.1: any photo, with a reason, in every status; the raiser reads the place and never the reason. */
    @Test
    void aHandlerTakesAnyAwayWithAReason() throws Exception {
        String reply = written(handler, "REPLY", "Repaired like this");
        long messages = db.queryForObject("select count(*) from notification_request where society_id = ?", Long.class, handler.society().getId()); // about the raising and the reply (US-14)
        for (String status : STATUSES) {
            db.update("update complaint set status = ?, resolved_at = case when ? in ('RESOLVED', 'CLOSED') then now() end, closed_at = case when ? = 'CLOSED' then now() end,"
                    + " closed_how = case when ? = 'CLOSED' then 'CONFIRMED' end where id = ?::uuid", status, status, status, status, id);
            String photo = switch (status) {
                case "OPEN" -> first;
                case "IN_PROGRESS" -> reply;
                case "RESOLVED" -> second;
                default -> null;
            };
            if (photo == null) {
                break;
            }
            Map<String, Object> before = row(id);
            for (String bad : new String[] {photo.equals(reply) ? "1234" : null, " ", " 1234 ", "x".repeat(201), "two\nlines", "bell\u0007 rings"}) {
                if (!(photo.equals(reply) && " ".equals(bad))) { // no reason at all is allowed for his own
                    invalid(remove(handler, photo, bad), "reason");
                }
            }
            ResultActions answer = remove(handler, photo, " " + REASON + " ").andExpect(status().isOk());
            assertThat(ComplaintPhotoRemovalIT.<List<String>>read(answer, "$.timeline[-1:].kind")).containsExactly("PHOTO_REMOVED");
            assertThat(ComplaintPhotoRemovalIT.<List<String>>read(answer, "$.timeline[-1:].reason")).containsExactly(REASON);
            assertThat(content(answer)).doesNotContain(photo);
            nothingElseMoved(before, ((Number) before.get("photo_count")).intValue() - 1);
            refused(download(raiser, MINE, id, photo), 404, "FILE_NOT_FOUND");
            refused(remove(handler, photo, REASON), 409, "COMPLAINT_ALREADY_REMOVED");
        }
        assertThat(his()).doesNotContain(REASON, "PHOTO_REMOVED", "COMMITTEE\",\"reason");
        assertThat(ComplaintPhotoRemovalIT.<List<String>>read(fetch(raiser, MINE + "/" + id), "$.photos[*].state")).containsExactly("REMOVED", "REMOVED");
        assertThat(audit()).extracting(r -> r.get("detail")).containsExactly(Map.of("by", "COMMITTEE", "reason", REASON), Map.of("by", "AUTHOR", "reason", REASON), Map.of("by", "COMMITTEE", "reason", REASON));
        assertThat(db.queryForObject("select count(*) from notification_request where society_id = ?", Long.class, handler.society().getId())).as("no message (AC-11.6)").isEqualTo(messages);
    }

    /** AC-11.3 for a handler: his own without a reason, but not of a closed complaint; there a reason is needed, as for any photo. */
    @Test
    void theOwnPhotoOfAHandler() throws Exception {
        String note = written(handler, "NOTE", "Not for him");
        String other = written(handler, "NOTE", "Not for him either");
        LoggedIn second = person(handler, "Meera Shah", Role.SOCIETY_ADMIN);
        invalid(remove(second, note, null), "reason");
        String read = his();
        remove(handler, note, null).andExpect(status().isOk());
        assertThat(his()).as("the raiser notices nothing").isEqualTo(read);
        db.update("update complaint set status = 'CLOSED', resolved_at = now(), closed_at = now(), closed_how = 'CONFIRMED' where id = ?::uuid", id);
        read = his();
        invalid(remove(handler, other, null), "reason");
        remove(handler, other, REASON).andExpect(status().isOk());
        assertThat(his()).as("the raiser notices nothing").isEqualTo(read);
        remove(second, first, REASON).andExpect(status().isOk());
    }

    /** AC-11.5, AC-5.11, trap: for the photo of a note the raiser gets the answer of an id that never existed. */
    @Test
    void whatTheRaiserCannotTakeAway() throws Exception {
        String reply = written(handler, "REPLY", "Repaired");
        String note = written(handler, "NOTE", "Not for him");
        LoggedIn elsewhere = owner(handler(), "Stranger");
        LoggedIn neighbour = owner(handler, "Neighbour");
        for (String status : List.of("OPEN", "CLOSED")) {
            if (status.equals("CLOSED")) {
                db.update("update complaint set status = 'CLOSED', resolved_at = now(), closed_at = now(), closed_how = 'CONFIRMED' where id = ?::uuid", id);
                refused(removeMine(raiser, first), 409, "COMPLAINT_CLOSED");
            }
            refused(removeMine(raiser, reply), 403, "FORBIDDEN");
            Map<String, Object> ofANote = read(refused(removeMine(raiser, note), 404, "FILE_NOT_FOUND"), "$");
            Map<String, Object> unknown = read(refused(removeMine(raiser, UUID.randomUUID()), 404, "FILE_NOT_FOUND"), "$");
            assertThat(with(ofANote, "instance", null, "requestId", null, "timestamp", null)).isEqualTo(with(unknown, "instance", null, "requestId", null, "timestamp", null));
            refused(remove(raiser, first, REASON), 403, "FORBIDDEN");
            refused(removeMine(neighbour, first), 404, "NOT_FOUND");
            refused(removeMine(elsewhere, first), 404, "NOT_FOUND");
            refused(removeMine(handler, first), 403, "FORBIDDEN");
        }
        removeMine(null, first).andExpect(status().isUnauthorized());
        send(raiser, delete(MINE + "/" + id + "/photos/" + first)).andExpect(status().isBadRequest());
        assertThat(row(id)).containsEntry("photo_count", 4);
        assertThat(List.of(fileStatus(first), fileStatus(reply), fileStatus(note))).containsOnly("ATTACHED");
    }

    @Test
    void whatAHandlerCannotTakeAway() throws Exception {
        LoggedIn both = owner(handler, "Sunita Rao");
        String ofAnother = photo(both);
        raise(both, form(null, "photoIds", List.of(ofAnother))).andExpect(status().isCreated());
        for (Object wrong : List.of(ofAnother, photo(handler), UUID.randomUUID())) {
            refused(remove(handler, wrong, REASON), 404, "FILE_NOT_FOUND");
            refused(remove(handler, wrong, null), 404, "FILE_NOT_FOUND");
        }
        refused(remove(handler(), first, REASON), 404, "NOT_FOUND");
        invalid(remove(handler, null, REASON), "targetId");
        assertThat(row(id)).containsEntry("photo_count", 2);
    }

    /** AC-8.9 for both addresses; two at the same moment; and the place that is free again counts (Q27) while it stays "removed". */
    @Test
    void once() throws Exception {
        UUID key = UUID.randomUUID();
        assertThat(together(java.util.Collections.nCopies(5, (Callable<Integer>) () -> removeMine(raiser, id, first, key).andReturn().getResponse().getStatus()))).containsOnly(204);
        refused(removeMine(raiser, id, second, key), 409, "COMPLAINT_ALREADY_SAVED");
        refused(removeMine(raiser, first), 409, "COMPLAINT_ALREADY_REMOVED");
        assertThat(kinds(id)).containsExactly("RAISED", "PHOTO_REMOVED");
        assertThat(both(() -> removeMine(raiser, second).andReturn().getResponse().getStatus(), () -> remove(handler, second, REASON).andReturn().getResponse().getStatus()))
                .containsAnyOf(200, 204).contains(409);
        assertThat(row(id)).containsEntry("photo_count", 0);
        db.update("update complaint set photo_count = 14 where id = ?::uuid", id);
        String last = written(raiser, "COMMENT", "The fifteenth");
        removeMine(raiser, last).andExpect(status().isNoContent());
        written(raiser, "COMMENT", "Again the fifteenth");
        assertThat(ComplaintPhotoRemovalIT.<List<String>>read(fetch(raiser, MINE + "/" + id), "$.photos[*].state")).containsExactly("REMOVED", "REMOVED");
    }

    /** AC-5.12: whoever cannot see the complaint any more cannot touch or open its photos. */
    @Test
    void afterTheAccessEnded() throws Exception {
        UUID flat = flat(handler);
        LoggedIn me = person(handler, "Tenant", Role.TENANT);
        link(me, flat, "TENANT", null);
        String photo = photo(me);
        String mine = read(raise(me, form(flat, "photoIds", List.of(photo))).andExpect(status().isCreated()), "$.id");
        download(me, MINE, mine, photo).andExpect(status().isOk());
        link(me, flat(handler), "OWNER", null);
        moveOut(me, flat);
        refused(download(me, MINE, mine, photo), 404, "NOT_FOUND");
        refused(removeMine(me, mine, photo, UUID.randomUUID()), 404, "NOT_FOUND");
        db.update("update flat_link set moved_out_on = coalesce(moved_in_on, current_date), end_reason = 'MOVED_OUT' where member_id = ? and moved_out_on is null", me.member().getId());
        refused(download(me, MINE, mine, photo), 403, "COMPLAINTS_NOT_LINKED");
        download(handler, ALL, mine, photo).andExpect(status().isOk());
    }
}
