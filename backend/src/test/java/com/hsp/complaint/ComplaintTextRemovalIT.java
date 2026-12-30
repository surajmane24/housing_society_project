package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** US-11 for texts: the text is gone from the record, and what it was, who and why stays for the committee. */
class ComplaintTextRemovalIT extends ComplaintApiSupport {

    private static final String REASON = "It names a neighbour";
    private static final String MARKER = "Zebrafish";

    LoggedIn handler;
    LoggedIn raiser;
    UUID id;

    @BeforeEach
    void people() {
        handler = person(handler(), "Handler Joshi", Role.COMMITTEE_MEMBER);
        raiser = owner(handler, "Ramesh Kulkarni");
        id = complaint(raiser, null, "title", MARKER + " title", "description", MARKER + " did it again.");
    }

    private ResultActions remove(LoggedIn who, Object complaint, String target, Object targetId, String reason) throws Exception {
        return step(who, ALL, complaint, "removals", UUID.randomUUID(), with(Map.of(), "target", target, "targetId", targetId, "reason", reason));
    }

    private UUID text(String kind, String side, String text) {
        LoggedIn who = side.equals("HANDLER") ? handler : raiser;
        return entry(who, id, kind, side, "text", text, "solve_by", kind.equals("RESOLVED") ? now() : null, "target_met", kind.equals("RESOLVED") ? true : null);
    }

    private String his() throws Exception {
        return content(fetch(raiser, MINE, "show", "ALL")) + content(fetch(raiser, MINE + "/" + id));
    }

    /** Everything about the complaint in the database, as text. */
    private String stored() {
        return db.queryForList("select * from complaint where id = ?", id) + " " + db.queryForList("select * from complaint_entry where complaint_id = ?", id) + " "
                + db.queryForList("select * from audit_log where society_id = ?", handler.society().getId());
    }

    private void nothingElseMoved(Map<String, Object> before) {
        for (String column : List.of("status", "state_version", "last_public_at", "answer_by", "solve_by", "first_answer_at", "round", "rating_stars", "comment_count", "note_count", "assignee_member_id")) {
            assertThat(row(id).get(column)).as(column).isEqualTo(before.get(column));
        }
    }

    /** AC-11.2, 11.4, 11.6, AC-6.3: title and description. */
    @Test
    void titleAndDescription() throws Exception {
        assertThat(ComplaintTextRemovalIT.<Integer>read(fetch(handler, ALL, "q", "zebra"), "$.totalItems")).isEqualTo(1);
        Map<String, Object> before = row(id);
        String read = his();
        Map<String, Object> view = read(remove(handler, id, "TITLE", null, " " + REASON + " ").andExpect(status().isOk()), "$");
        assertThat(view.get("title")).isNull();
        assertThat(view.get("titleRemovedAt")).isNotNull();
        assertThat(ComplaintTextRemovalIT.<Integer>read(fetch(handler, ALL, "q", "zebra"), "$.totalItems")).as("the description is still there").isEqualTo(1);
        remove(handler, id, "DESCRIPTION", null, REASON).andExpect(status().isOk());
        assertThat(ComplaintTextRemovalIT.<Integer>read(fetch(handler, ALL, "q", "zebra"), "$.totalItems")).isZero();
        assertThat(ComplaintTextRemovalIT.<Integer>read(fetch(raiser, MINE, "q", "zebra"), "$.totalItems")).isZero();
        assertThat(stored()).doesNotContainIgnoringCase(MARKER);
        nothingElseMoved(before);

        assertThat(db.queryForList("select removed_kind || '|' || reason || '|' || audience from complaint_entry where complaint_id = ? order by created_at", String.class, id))
                .containsExactly("TITLE|" + REASON + "|HANDLERS", "DESCRIPTION|" + REASON + "|HANDLERS");
        Map<String, Object> audit = db.queryForMap("select actor, detail::text as detail from audit_log where target_id = ? and action = 'COMPLAINT_TEXT_REMOVED' order by occurred_at limit 1", id);
        assertThat(audit).containsEntry("actor", handler.person().getId().toString());
        assertThat((String) audit.get("detail")).contains("TITLE", REASON);

        // the raiser: the two texts and when, and nothing else, above all not the reason
        Map<String, Object> hisView = read(fetch(raiser, MINE + "/" + id), "$");
        assertThat(hisView.get("title")).isNull();
        String expected = read.replace("\"" + MARKER + " title\"", "null").replace("\"" + MARKER + " did it again.\"", "null")
                .replace("\"titleRemovedAt\":null", "\"titleRemovedAt\":\"" + hisView.get("titleRemovedAt") + "\"")
                .replace("\"descriptionRemovedAt\":null", "\"descriptionRemovedAt\":\"" + hisView.get("descriptionRemovedAt") + "\"");
        assertThat(his()).isEqualTo(expected);
    }

    /** B-074 (AC-B074.1, .3, .4): the place, on every address that shows it, in every status; the category, the numbers and "Common area" stay. */
    @Test
    void thePlace() throws Exception {
        for (String status : STATUSES) {
            UUID c = complaint(raiser, null, with(Map.of("place", MARKER + " gate"), state(status)).entrySet().stream().flatMap(e -> java.util.stream.Stream.of(e.getKey(), e.getValue())).toArray());
            assertThat(content(fetch(raiser, MINE, "show", "ALL"))).contains(MARKER + " gate");
            Map<String, Object> before = row(c);
            Map<String, Object> view = read(remove(handler, c, "PLACE", null, REASON).andExpect(status().isOk()), "$");
            assertThat(view).containsEntry("place", null).containsEntry("about", "COMMON_AREA").containsEntry("title", "Lift stops");
            assertThat(view.get("placeRemovedAt")).isNotNull();
            Map<String, Object> hisView = read(fetch(raiser, MINE + "/" + c), "$");
            assertThat(hisView).containsEntry("place", null).containsEntry("placeRemovedAt", view.get("placeRemovedAt"));
            assertThat(content(fetch(raiser, MINE + "/" + c))).as("not why, and not who").doesNotContain(REASON).doesNotContain("Handler Joshi");
            for (ResultActions list : List.of(fetch(raiser, MINE, "show", "ALL"), fetch(handler, ALL))) {
                assertThat(content(list.andExpect(status().isOk()))).doesNotContain(MARKER + " gate");
            }
            Map<String, Object> after = row(c);
            for (String column : List.of("number", "category", "about", "status", "state_version", "last_public_at", "answer_by", "solve_by", "round")) {
                assertThat(after.get(column)).as(column).isEqualTo(before.get(column));
            }
            assertThat(after.toString() + db.queryForList("select * from complaint_entry where complaint_id = ?", c) + db.queryForList("select * from audit_log where target_id = ?", c))
                    .doesNotContain("gate").contains("PLACE", REASON);
            refused(remove(handler, c, "PLACE", null, REASON), 409, "COMPLAINT_ALREADY_REMOVED");
        }
    }

    /** B-074: a place that was never given, or a complaint about a flat, has none; nobody but the Committee of this society takes it away. */
    @Test
    void whoTakesThePlaceAway() throws Exception {
        refused(remove(handler, id, "PLACE", null, REASON), 404, "NOT_FOUND");
        refused(remove(handler, complaint(raiser, flat(handler)), "PLACE", null, REASON), 404, "NOT_FOUND");
        UUID c = complaint(raiser, null, "place", MARKER + " gate");
        invalid(remove(handler, c, "PLACE", c, REASON), "targetId");
        invalid(remove(handler, c, "PLACE", null, null), "reason");
        LoggedIn neighbour = owner(handler, "Asha Rao");
        LoggedIn elsewhere = handler();
        for (LoggedIn who : List.of(raiser, neighbour, owner(elsewhere, "Stranger"))) {
            refused(remove(who, c, "PLACE", null, REASON), 403, "FORBIDDEN");
        }
        refused(remove(elsewhere, c, "PLACE", null, REASON), 404, "NOT_FOUND");
        assertThat(row(c)).containsEntry("place", MARKER + " gate").containsEntry("place_removed_at", null);
        remove(handler, c, "PLACE", null, REASON).andExpect(status().isOk());
        // nobody else sees that something was taken away
        refused(fetch(neighbour, MINE + "/" + c), 404, "NOT_FOUND");
        refused(fetch(elsewhere, ALL + "/" + c), 404, "NOT_FOUND");
        assertThat(content(fetch(elsewhere, ALL))).doesNotContain(c.toString());
    }

    /** Every kind of entry with a text; for a note the raiser notices nothing at all. */
    @Test
    void theTextOfAnEntry() throws Exception {
        String[][] kinds = {{"COMMENT", "RAISER", "COMMENT"}, {"COMMENT", "HANDLER", "COMMENT"}, {"NOTE", "HANDLER", "NOTE"}, {"RESOLVED", "HANDLER", "RESOLUTION_NOTE"},
                {"REOPENED_BY_RAISER", "RAISER", "REASON"}, {"REOPENED_BY_HANDLER", "HANDLER", "REASON"}, {"WITHDRAWN", "RAISER", "REASON"}};
        for (String[] k : kinds) {
            String marker = "Quagga" + k[0] + k[1];
            UUID entry = text(k[0], k[1], marker);
            Map<String, Object> before = row(id);
            String read = his();
            ResultActions answer = remove(handler, id, "ENTRY_TEXT", entry, REASON).andExpect(status().isOk());
            assertThat(content(answer)).as(k[0]).doesNotContain(marker);
            assertThat(ComplaintTextRemovalIT.<List<String>>read(answer, "$.timeline[-1:].kind")).containsExactly("TEXT_REMOVED");
            assertThat(ComplaintTextRemovalIT.<List<String>>read(answer, "$.timeline[-1:].removedKind")).containsExactly(k[2]);
            assertThat(ComplaintTextRemovalIT.<List<String>>read(answer, "$.timeline[-1:].refEntryId")).containsExactly(entry.toString());
            assertThat(ComplaintTextRemovalIT.<List<String>>read(answer, "$.timeline[-1:].reason")).containsExactly(REASON);
            assertThat(db.queryForMap("select text from complaint_entry where id = ?", entry)).containsEntry("text", null);
            assertThat(stored()).doesNotContain(marker);
            nothingElseMoved(before);
            if (k[0].equals("NOTE")) {
                assertThat(his()).as("not one byte").isEqualTo(read);
            } else {
                Instant at = at(db.queryForObject("select text_removed_at from complaint_entry where id = ?", java.sql.Timestamp.class, entry));
                assertThat(his()).as(k[0]).isEqualTo(read.replace("\"text\":\"" + marker + "\",\"textRemovedAt\":null", "\"text\":null,\"textRemovedAt\":\"" + at + "\"")).isNotEqualTo(read);
            }
            refused(remove(handler, id, "ENTRY_TEXT", entry, REASON), 409, "COMPLAINT_ALREADY_REMOVED");
        }
    }

    /** AC-12.7. */
    @Test
    void theTextOfARating() throws Exception {
        db.update("update complaint set status = 'CLOSED', closed_how = 'CONFIRMED', closed_at = now(), resolved_at = now(), rated_at = now(), rating_stars = 2, rating_text = 'Quagga' where id = ?", id);
        Map<String, Object> before = row(id);
        ResultActions answer = remove(handler, id, "RATING_TEXT", null, REASON).andExpect(status().isOk());
        assertThat(ComplaintTextRemovalIT.<Integer>read(answer, "$.rating.stars")).isEqualTo(2);
        assertThat(ComplaintTextRemovalIT.<Object>read(answer, "$.rating.text")).isNull();
        assertThat(ComplaintTextRemovalIT.<Object>read(fetch(raiser, MINE + "/" + id), "$.rating.textRemovedAt")).isNotNull();
        assertThat(stored()).doesNotContain("Quagga");
        nothingElseMoved(before);
        refused(remove(handler, id, "RATING_TEXT", null, REASON), 409, "COMPLAINT_ALREADY_REMOVED");
    }

    @Test
    void whatCannotBeTakenAway() throws Exception {
        UUID other = complaint(raiser, null);
        UUID ofTheOther = entry(raiser, other, "COMMENT", "RAISER", "text", "Hello?");
        UUID withoutText = entry(handler, id, "STARTED", "HANDLER");
        UUID withdrawn = entry(raiser, id, "WITHDRAWN", "RAISER");
        LoggedIn elsewhere = handler();
        UUID theirs = complaint(owner(elsewhere, "Stranger"), null);
        UUID ofTheirs = entry(elsewhere, theirs, "NOTE", "HANDLER", "text", "Hello?");
        for (Object entry : List.of(ofTheOther, withoutText, withdrawn, ofTheirs, UUID.randomUUID())) {
            refused(remove(handler, id, "ENTRY_TEXT", entry, REASON), 404, "NOT_FOUND");
        }
        refused(remove(handler, id, "RATING_TEXT", null, REASON), 404, "NOT_FOUND");
        refused(remove(handler, theirs, "TITLE", null, REASON), 404, "NOT_FOUND");
        remove(handler, id, "TITLE", null, REASON).andExpect(status().isOk());
        refused(remove(handler, id, "TITLE", null, REASON), 409, "COMPLAINT_ALREADY_REMOVED");
        // the reason of a removal is no text that can be taken away
        UUID removal = db.queryForObject("select id from complaint_entry where complaint_id = ? and kind = 'TEXT_REMOVED'", UUID.class, id);
        refused(remove(handler, id, "ENTRY_TEXT", removal, REASON), 404, "NOT_FOUND");

        for (String target : new String[] {null, "", "title", "NUMBER", "Place"}) {
            invalid(remove(handler, id, target, null, REASON), "target");
        }
        for (String reason : new String[] {null, " ", " 1234 ", "x\u00a0\u00a0\u00a0\u00a0", "x\u200b\u200b\u200b\u200b", "\u200b\ufeff\u2060\u200c\u200d", "x".repeat(201), "two\nlines", "bell\u0007 rings"}) {
            invalid(remove(handler, id, "DESCRIPTION", null, reason), "reason");
        }
        invalid(remove(handler, id, "ENTRY_TEXT", null, "x"), "targetId", "reason");
        invalid(remove(handler, id, "DESCRIPTION", ofTheOther, REASON), "targetId");
        assertThat(row(id)).containsEntry("description", MARKER + " did it again.");
    }

    /** AC-11.5. */
    @Test
    void theRaiserTakesNothingAway() throws Exception {
        UUID his = text("COMMENT", "RAISER", "Mine");
        refused(remove(raiser, id, "TITLE", null, REASON), 403, "FORBIDDEN");
        refused(remove(raiser, id, "ENTRY_TEXT", his, REASON), 403, "FORBIDDEN");
        step(raiser, MINE, id, "removals", UUID.randomUUID(), Map.of("target", "TITLE", "reason", REASON)).andExpect(status().is4xxClientError());
        assertThat(stored()).contains(MARKER + " title", "Mine");
    }

    /** In every status; the same request twice; two at the same moment. */
    @Test
    void onceAlsoForTwo() throws Exception {
        for (String status : STATUSES) {
            UUID c = complaint(raiser, null, state(status));
            UUID key = UUID.randomUUID();
            Map<String, Object> body = Map.of("target", "TITLE", "reason", REASON);
            String first = content(step(handler, ALL, c, "removals", key, body).andExpect(status().isOk()));
            assertThat(content(step(handler, ALL, c, "removals", key, body).andExpect(status().isOk()))).isEqualTo(first);
            assertThat(kinds(c)).containsExactly("TEXT_REMOVED");
            Callable<Integer> call = () -> remove(handler, c, "DESCRIPTION", null, REASON).andReturn().getResponse().getStatus();
            assertThat(both(call, call)).containsExactlyInAnyOrder(200, 409);
        }
        assertThat(db.queryForObject("select count(*) from notification_request where society_id = ?", Long.class, handler.society().getId())).as("no message (AC-11.6)").isZero();
    }
}
