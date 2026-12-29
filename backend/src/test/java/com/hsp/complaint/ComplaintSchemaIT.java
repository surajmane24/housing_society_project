package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.complaint.entity.ActorSide;
import com.hsp.complaint.entity.ComplaintCategory;
import com.hsp.complaint.entity.EntryAudience;
import com.hsp.complaint.entity.EntryKind;
import com.hsp.complaint.entity.RemovedKind;
import com.hsp.complaint.entity.ReminderKind;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;

/** F-009 T-7: what the database itself refuses in V25, whatever the code does (design 0.3). */
class ComplaintSchemaIT extends ComplaintApiSupport {

    private static final String EMOJI = "\uD83D\uDE00";

    LoggedIn handler;
    LoggedIn raiser;
    UUID flat;
    UUID id;

    @BeforeEach
    void aComplaint() {
        handler = handler();
        raiser = owner(handler, "Ramesh Kulkarni");
        flat = db.queryForObject("select flat_id from flat_link where member_id = ?", UUID.class, raiser.member().getId());
        id = complaint(raiser, flat);
    }

    private void refused(String constraint, String table, Map<String, Object> row) {
        assertThatThrownBy(() -> insert(table, row)).as("%s %s", constraint, row).isInstanceOf(DataAccessException.class).hasMessageContaining("\"" + constraint + "\"");
    }

    private void refusedComplaint(String constraint, Object... changes) {
        refused(constraint, "complaint", complaintRow(raiser, flat, changes));
    }

    private void refusedEntry(String constraint, String kind, String side, Object... changes) {
        refused(constraint, "complaint_entry", entryRow(handler, id, kind, side, changes));
    }

    // ---- complaint ----

    @Test
    void theTextsOfAComplaint() {
        refusedComplaint("ck_complaint_title", "title", "ab");
        refusedComplaint("ck_complaint_title", "title", EMOJI.repeat(2));
        refusedComplaint("ck_complaint_title", "title", "two\nlines");
        refusedComplaint("ck_complaint_title", "title", null);
        refusedComplaint("ck_complaint_title", "title_removed_at", now()); // removed and still there
        refusedComplaint("ck_complaint_description", "description", "too short");
        refusedComplaint("ck_complaint_description", "description", "x".repeat(2001));
        refusedComplaint("ck_complaint_description", "description", "two lines\r\nof a text");
        refusedComplaint("ck_complaint_description", "description_removed_at", now());
        complaint(raiser, flat, "title", EMOJI.repeat(120), "description", EMOJI.repeat(2000));
        complaint(raiser, flat, "title", null, "title_removed_at", now(), "description", null, "description_removed_at", now());
    }

    @Test
    void aRemovedTextIsNotInTheSearchAnyMore() {
        UUID found = complaint(raiser, flat, "title", "Zebra CROSSING");
        assertThat(db.queryForObject("select search_text from complaint where id = ?", String.class, found)).startsWith("zebra crossing it stops");
        db.update("update complaint set title = null, title_removed_at = now() where id = ?", found);
        assertThat(db.queryForObject("select search_text from complaint where id = ?", String.class, found)).doesNotContain("zebra");
    }

    @Test
    void aFlatOrAPlaceNeverBoth() {
        refusedComplaint("ck_complaint_about", "place", "B wing lift");
        refusedComplaint("ck_complaint_about", "flat_id", null);
        refused("ck_complaint_about", "complaint", complaintRow(raiser, null, "flat_id", flat));
        refused("ck_complaint_place", "complaint", complaintRow(raiser, null, "place", ""));
        complaint(raiser, null, "place", "B wing lift, 3rd floor");
        complaint(raiser, null);
    }

    /** V41 (B-074). */
    @Test
    void aPlaceThatWasTakenAway() {
        refused("ck_complaint_place_removed", "complaint", complaintRow(raiser, null, "place", "B wing lift", "place_removed_at", now())); // removed and still there
        refusedComplaint("ck_complaint_place_removed", "place_removed_at", now()); // a flat never had one
        complaint(raiser, null, "place_removed_at", now());
    }

    /** V41 (B-075): the planner of the database keeps no sample of a text, or of a value that is made from one. */
    @Test
    void noSampleOfAText() {
        for (int i = 0; i < 30; i++) {
            UUID c = complaint(raiser, null, "title", "Samplezz title", "description", "Samplezz description", "place", "Samplezz place", "work_given_to", "Samplezz work", "request_hash", "5a".repeat(32));
            entry(handler, c, "COMMENT", "HANDLER", "text", "Samplezz text", "request_key", UUID.randomUUID(), "request_hash", "5b".repeat(32));
        }
        db.execute("analyze complaint");
        db.execute("analyze complaint_entry");
        List<Map<String, Object>> samples = db.queryForList("select * from pg_stats where tablename in ('complaint', 'complaint_entry')");
        assertThat(samples).isNotEmpty();
        assertThat(samples.toString().toLowerCase(java.util.Locale.ROOT)).contains("lift").doesNotContain("samplezz").doesNotContain("5a".repeat(32)).doesNotContain("5b".repeat(32));
    }

    @Test
    void statusAndClosing() {
        refusedComplaint("ck_complaint_closed", "closed_at", now());
        refusedComplaint("ck_complaint_closed", "status", "CLOSED", "resolved_at", now());
        refusedComplaint("ck_complaint_resolved", "status", "RESOLVED");
        refusedComplaint("ck_complaint_resolved", "resolved_at", now());
        refusedComplaint("ck_complaint_resolved", "status", "CLOSED", "closed_how", "WITHDRAWN", "closed_at", now(), "resolved_at", now());
        refusedComplaint("ck_complaint_resolved", "status", "CLOSED", "closed_how", "AUTO", "closed_at", now());
        for (String status : STATUSES) {
            complaint(raiser, flat, state(status));
        }
        complaint(raiser, flat, "status", "CLOSED", "closed_how", "WITHDRAWN", "closed_at", now());
    }

    @Test
    void limitsOfRoundsCountsAndRating() {
        refusedComplaint("ck_complaint_rounds", "raiser_reopen_count", 3, "round", 4);
        refusedComplaint("ck_complaint_rounds", "raiser_reopen_count", 1, "round", 1);
        refusedComplaint("ck_complaint_counts", "photo_count", 16);
        refusedComplaint("ck_complaint_counts", "comment_count", 60, "note_count", 41);
        refusedComplaint("ck_complaint_rating", "rating_stars", 5, "rated_at", now()); // not closed
        Object[] closed = state("CLOSED");
        refused("ck_complaint_rating", "complaint", with(complaintRow(raiser, flat, closed), "rating_stars", 6, "rated_at", now()));
        refused("ck_complaint_rating", "complaint", with(complaintRow(raiser, flat, closed), "rating_text", "Good", "rated_at", now()));
        refusedComplaint("ck_complaint_rating", "status", "CLOSED", "closed_how", "WITHDRAWN", "closed_at", now(), "rating_stars", 5, "rated_at", now());
        insert("complaint", with(complaintRow(raiser, flat, closed), "rating_stars", 5, "rated_at", now(), "rating_text_removed_at", now()));
    }

    @Test
    void theAssigneeIsAPersonOfTheSameSociety() {
        LoggedIn other = handler();
        refusedComplaint("ck_complaint_assigned", "assignee_member_id", handler.member().getId());
        refusedComplaint("fk_complaint_assignee", "assignee_member_id", other.member().getId(), "assigned_by_member_id", handler.member().getId(), "assigned_at", now());
        refusedComplaint("fk_complaint_raised_by", "raised_by_member_id", other.member().getId());
        refusedComplaint("fk_complaint_flat", "flat_id", flat(other));
        complaint(raiser, flat, "assignee_member_id", handler.member().getId(), "assigned_by_member_id", handler.member().getId(), "assigned_at", now());
    }

    @Test
    void oneNumberAndOneRequestPerSociety() {
        Map<String, Object> first = db.queryForMap("select number, request_key from complaint where id = ?", id);
        refusedComplaint("ux_complaint_number", "number", first.get("number"));
        refusedComplaint("ux_complaint_request", "request_key", first.get("request_key"));
    }

    // ---- complaint_entry ----

    /** The enum decides the audience in the code, the CHECK in the database: every kind is tried both ways. */
    @Test
    void everyKindHasTheOneAudienceOfTheCode() {
        for (EntryKind kind : EntryKind.values()) {
            Map<String, Object> row = validEntry(kind);
            assertThat(row).as(kind.name()).containsEntry("audience", kind.audience().name());
            String wrong = (kind.audience() == EntryAudience.ALL ? EntryAudience.HANDLERS : EntryAudience.ALL).name();
            refused("ck_complaint_entry_audience", "complaint_entry", with(row, "audience", wrong));
            insert("complaint_entry", row);
        }
    }

    private Map<String, Object> validEntry(EntryKind kind) {
        return switch (kind) {
            case RAISED, CONFIRMED, WITHDRAWN, RATED -> entryRow(raiser, id, kind.name(), "RAISER");
            case REOPENED_BY_RAISER -> entryRow(raiser, id, kind.name(), "RAISER", "text", "Still leaking");
            case REOPENED_BY_HANDLER, COMMENT, NOTE -> entryRow(handler, id, kind.name(), "HANDLER", "text", "Plumber comes");
            case ASSIGNED -> entryRow(handler, id, kind.name(), "HANDLER", "assignee_member_id", handler.member().getId());
            case UNASSIGNED, WORK_GIVEN_CHANGED, STARTED -> entryRow(handler, id, kind.name(), "HANDLER");
            case RESOLVED -> entryRow(handler, id, kind.name(), "HANDLER", "text", "Pipe replaced", "solve_by", now(), "target_met", true);
            case CATEGORY_CHANGED -> entryRow(handler, id, kind.name(), "HANDLER", "old_category", "LIFT", "new_category", "PARKING");
            case TEXT_REMOVED -> entryRow(handler, id, kind.name(), "HANDLER", "removed_kind", "TITLE", "reason", "Names a person");
            case PHOTO_REMOVED -> entryRow(raiser, id, kind.name(), "RAISER", "removed_kind", "PHOTO"); // the author needs no reason
            case AUTO_CLOSED -> entryRow(handler, id, kind.name(), "SYSTEM");
            case PHOTOS_EXPIRED -> entryRow(handler, id, kind.name(), "SYSTEM", "removed_count", 2);
        };
    }

    @Test
    void whoMayDoWhat() {
        refusedEntry("ck_complaint_entry_who", "NOTE", "RAISER", "text", "Secret");
        refusedEntry("ck_complaint_entry_who", "CONFIRMED", "HANDLER");
        refusedEntry("ck_complaint_entry_who", "WITHDRAWN", "HANDLER");
        refusedEntry("ck_complaint_entry_who", "RATED", "HANDLER");
        refusedEntry("ck_complaint_entry_who", "RESOLVED", "RAISER", "text", "Solved", "solve_by", now(), "target_met", true);
        refusedEntry("ck_complaint_entry_who", "AUTO_CLOSED", "HANDLER");
        refusedEntry("ck_complaint_entry_side", "STARTED", "HANDLER", "actor_member_id", null);
    }

    @Test
    void theTextsOfAnEntry() {
        refusedEntry("ck_complaint_entry_text_required", "RESOLVED", "HANDLER", "solve_by", now(), "target_met", true);
        refusedEntry("ck_complaint_entry_text_required", "COMMENT", "HANDLER");
        refusedEntry("ck_complaint_entry_text_kind", "RESOLVED", "HANDLER", "text", "Done", "solve_by", now(), "target_met", true);
        refusedEntry("ck_complaint_entry_text_kind", "STARTED", "HANDLER", "text", "Hello");
        refusedEntry("ck_complaint_entry_text_kind", "REOPENED_BY_HANDLER", "HANDLER", "text", "x".repeat(201));
        refusedEntry("ck_complaint_entry_text", "COMMENT", "HANDLER", "text", "Hello", "text_removed_at", now()); // removed and still there
        refusedEntry("ck_complaint_entry_removal", "COMMENT", "HANDLER", "text", "Hello", "reason", "A reason");
        refusedEntry("ck_complaint_entry_removal", "TEXT_REMOVED", "HANDLER", "removed_kind", "TITLE");
        refusedEntry("ck_complaint_entry_resolved", "RESOLVED", "HANDLER", "text", "Pipe replaced");
        refusedEntry("ck_complaint_entry_category", "CATEGORY_CHANGED", "HANDLER", "old_category", "LIFT");
        entry(handler, id, "NOTE", "HANDLER", "text", EMOJI.repeat(5));
        entry(handler, id, "RESOLVED", "HANDLER", "text_removed_at", now(), "solve_by", now(), "target_met", false);
    }

    @Test
    void oneStepPerRequest() {
        UUID key = UUID.randomUUID();
        String hash = "a".repeat(64);
        entry(handler, id, "COMMENT", "HANDLER", "text", "Once", "request_key", key, "request_hash", hash);
        refusedEntry("ux_complaint_entry_request", "COMMENT", "HANDLER", "text", "Once", "request_key", key, "request_hash", hash);
        refusedEntry("ck_complaint_entry_request", "COMMENT", "HANDLER", "text", "Once", "request_key", UUID.randomUUID());
    }

    // ---- the other tables ----

    @Test
    void aPhotoRowNeedsItsFile() {
        Map<String, Object> photo = audited(raiser, "complaint_id", id, "audience", "ALL", "position", 1, "kind", "JPEG", "uploaded_by_member_id", raiser.member().getId());
        refused("fk_complaint_photo_file", "complaint_photo", photo);
        refused("ck_complaint_photo_kind", "complaint_photo", with(photo, "kind", "PDF"));
        refused("ck_complaint_photo_position", "complaint_photo", with(photo, "position", 4));
        refused("ck_complaint_photo_audience", "complaint_photo", with(photo, "audience", "HANDLERS"));
        refused("ck_complaint_photo_removed", "complaint_photo", with(photo, "removed_at", now()));
    }

    @Test
    void oneReminderPerTarget() {
        for (ReminderKind kind : ReminderKind.values()) {
            Map<String, Object> reminder = audited(raiser, "complaint_id", id, "kind", kind.name(), "target_at", now());
            insert("complaint_reminder", reminder);
            refused("ux_complaint_reminder_once", "complaint_reminder", with(reminder, "id", UUID.randomUUID()));
            insert("complaint_reminder", with(reminder, "id", UUID.randomUUID(), "target_at", now().plus(Duration.ofDays(1))));
        }
    }

    /** A value of an enum that the database does not know would be a server error at the first use. */
    @Test
    void theDatabaseKnowsEveryValueOfTheCode() {
        for (ComplaintCategory category : ComplaintCategory.values()) {
            complaint(raiser, flat, "category", category.name());
        }
        for (RemovedKind kind : RemovedKind.values()) {
            entry(handler, id, kind == RemovedKind.PHOTO ? "PHOTO_REMOVED" : "TEXT_REMOVED", ActorSide.HANDLER.name(), "removed_kind", kind.name(), "reason", "Names a person");
        }
        refusedComplaint("ck_complaint_category", "category", "BILLS");
    }

    /** X-12: ids of societies only, for the clock of slice 4. */
    @Test
    void theClockFindsTheSocietiesWithWork() {
        LoggedIn idle = owner(handler(), "Sunita Rao");
        complaint(idle, null, state("CLOSED"));
        assertThat(db.queryForList("select s from hsp_rls.societies_with_complaint_work() s", UUID.class)).contains(raiser.society().getId()).doesNotContain(idle.society().getId());
        db.update("update complaint set photo_count = 1 where society_id = ?", idle.society().getId());
        assertThat(db.queryForList("select s from hsp_rls.societies_with_complaint_work() s", UUID.class)).contains(idle.society().getId());
    }
}
