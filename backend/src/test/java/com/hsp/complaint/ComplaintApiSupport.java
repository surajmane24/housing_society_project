package com.hsp.complaint;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.ResidentApiSupport;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/**
 * What the complaint tests share: a handler, and rows of the complaint tables written straight into the database, so that a test can start from any state.
 * People, flats, links, requests: {@link ResidentApiSupport}.
 */
abstract class ComplaintApiSupport extends ResidentApiSupport {

    protected static final String MINE = "/api/v1/my-complaints";
    protected static final String ALL = "/api/v1/complaints";
    protected static final List<String> STATUSES = List.of("OPEN", "IN_PROGRESS", "RESOLVED", "CLOSED");

    /** A Committee member of a new society, without a flat. */
    protected LoggedIn handler() {
        return login.active(Set.of(Role.COMMITTEE_MEMBER));
    }

    /** A valid form about this flat, or about a common area when it is null. */
    protected static Map<String, Object> form(UUID flat, Object... changes) {
        Map<String, Object> f = Map.of("category", "LIFT", "about", flat == null ? "COMMON_AREA" : "FLAT", "title", "Lift stops", "description", "It stops between two floors.");
        return with(with(f, "flatId", flat), changes);
    }

    protected ResultActions raise(LoggedIn who, Object key, Map<String, Object> form) throws Exception {
        return send(who, post(MINE).header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content(body(form)));
    }

    protected ResultActions raise(LoggedIn who, Map<String, Object> form) throws Exception {
        return raise(who, UUID.randomUUID(), form);
    }

    protected Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    /** The columns of an open complaint raised an hour ago; about the flat, or about a common area when it is null. */
    protected Map<String, Object> complaintRow(LoggedIn raiser, UUID flat, Object... changes) {
        Instant raised = now().minus(Duration.ofHours(1));
        Map<String, Object> row = audited(raiser, "number", nextNumber(raiser), "category", "LIFT", "about", flat == null ? "COMMON_AREA" : "FLAT",
                "title", "Lift stops", "description", "It stops between two floors.", "status", "OPEN", "raised_by_member_id", raiser.member().getId(), "raised_at", raised,
                "answer_by", raised.plus(Duration.ofHours(4)), "solve_from", raised, "solve_by", raised.plus(Duration.ofDays(2)), "last_public_at", raised,
                "request_key", UUID.randomUUID(), "request_hash", "0".repeat(64));
        return with(with(row, "flat_id", flat), changes);
    }

    /** What a complaint of this status needs besides (V25). */
    protected Object[] state(String status) {
        return switch (status) {
            case "RESOLVED" -> new Object[] {"status", status, "resolved_at", now()};
            case "CLOSED" -> new Object[] {"status", status, "resolved_at", now(), "closed_at", now(), "closed_how", "CONFIRMED"};
            default -> new Object[] {"status", status};
        };
    }

    protected Map<String, Object> entryRow(LoggedIn actor, UUID complaint, String kind, String side, Object... changes) {
        boolean handlers = Set.of("ASSIGNED", "UNASSIGNED", "WORK_GIVEN_CHANGED", "CATEGORY_CHANGED", "NOTE", "TEXT_REMOVED", "PHOTO_REMOVED", "PHOTOS_EXPIRED").contains(kind);
        Map<String, Object> row = audited(actor, "complaint_id", complaint, "kind", kind, "audience", handlers ? "HANDLERS" : "ALL", "happened_at", now(),
                "actor_side", side, "round", 1);
        return with(with(row, "actor_member_id", "SYSTEM".equals(side) ? null : actor.member().getId()), changes);
    }

    /** Stores the row and gives its id. */
    protected UUID insert(String table, Map<String, Object> row) {
        List<Object> values = row.values().stream().map(v -> v instanceof Instant i ? Timestamp.from(i) : v).toList();
        db.update("insert into " + table + " (" + String.join(", ", row.keySet()) + ") values (" + String.join(", ", Collections.nCopies(row.size(), "?")) + ")", values.toArray());
        return (UUID) row.get("id");
    }

    protected UUID complaint(LoggedIn raiser, UUID flat, Object... changes) {
        return insert("complaint", complaintRow(raiser, flat, changes));
    }

    protected UUID entry(LoggedIn actor, UUID complaint, String kind, String side, Object... changes) {
        return insert("complaint_entry", entryRow(actor, complaint, kind, side, changes));
    }

    protected static Map<String, Object> audited(LoggedIn of, Object... columns) {
        Timestamp now = Timestamp.from(Instant.now());
        return with(with(Map.of(), "id", UUID.randomUUID(), "society_id", of.society().getId(), "created_at", now, "created_by", "test", "updated_at", now, "updated_by", "test"), columns);
    }

    private long nextNumber(LoggedIn of) {
        return db.queryForObject("insert into complaint_counter (society_id, last_number) values (?, 1) on conflict (society_id) do update set last_number = complaint_counter.last_number + 1"
                + " returning last_number", Long.class, of.society().getId());
    }
}
