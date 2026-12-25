package com.hsp.complaint;

import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.FaultyObjectStore;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.ResidentApiSupport;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPhotos;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

/**
 * What the complaint tests share: a handler, and rows of the complaint tables written straight into the database, so that a test can start from any state.
 * People, flats, links, requests: {@link ResidentApiSupport}.
 */
abstract class ComplaintApiSupport extends ResidentApiSupport {

    protected static final String MINE = "/api/v1/my-complaints";
    protected static final String ALL = "/api/v1/complaints";
    protected static final String PHOTOS = "/api/v1/complaint-photos";
    private static final Set<String> PUTS = Set.of("assignee", "work-given-to", "category");
    protected static final List<String> STATUSES = List.of("OPEN", "IN_PROGRESS", "RESOLVED", "CLOSED");

    @Autowired protected FaultyObjectStore store;

    @AfterEach
    void aWorkingStoreAgain() {
        store.repair();
    }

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

    /** Days, ids and numbers as parameters too. */
    protected ResultActions fetch(LoggedIn who, String path, Object... query) throws Exception {
        return fetch(who, path, Arrays.stream(query).map(String::valueOf).toArray(String[]::new));
    }

    /** A step on a complaint, a comment, a removal: whatever is written under its address. */
    protected ResultActions step(LoggedIn who, String family, Object id, String step, Object key, Map<String, Object> body) throws Exception {
        String path = family + "/" + id + "/" + step;
        return send(who, (PUTS.contains(step) ? put(path) : post(path)).header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content(body(body)));
    }

    /** A step of a handler who has the complaint open as it is now. {@code body}: name, value, name, value. */
    protected ResultActions act(LoggedIn handler, Object id, String step, Object... body) throws Exception {
        return step(handler, ALL, id, step, UUID.randomUUID(), with(Map.of("stateVersion", stateVersion(id)), body));
    }

    /** The same, and it must work. */
    protected ResultActions done(LoggedIn handler, Object id, String step, Object... body) throws Exception {
        return act(handler, id, step, body).andExpect(status().isOk());
    }

    /** A step of the raiser who has the complaint open as it is now. */
    protected ResultActions answer(LoggedIn raiser, Object id, String step, Object... body) throws Exception {
        return step(raiser, MINE, id, step, UUID.randomUUID(), with(Map.of("statusVersion", statusVersion(id)), body));
    }

    /** The same, and it must work. */
    protected ResultActions answered(LoggedIn raiser, Object id, String step, Object... body) throws Exception {
        return answer(raiser, id, step, body).andExpect(status().isOk());
    }

    /** Written out from the design (0.7), not read from the code: 2 x (round - 1) + the place of the status. */
    protected long statusVersion(Object id) {
        Map<String, Object> row = row(id);
        return 2 * (((Number) row.get("round")).longValue() - 1) + STATUSES.indexOf((String) row.get("status"));
    }

    /** Starts the call while somebody else holds the row of the complaint, does {@code meanwhile} as soon as the call waits, and lets it go on. */
    protected <T> T whileItWaits(Object id, Callable<T> call, Runnable meanwhile) throws Exception {
        try (ExecutorService pool = Executors.newSingleThreadExecutor(); Connection other = OwnerJdbc.dataSource().getConnection()) {
            other.setAutoCommit(false);
            Future<T> answer;
            try {
                try (PreparedStatement lock = other.prepareStatement("select id from complaint where id = ?::uuid for update")) {
                    lock.setString(1, id.toString());
                    lock.executeQuery();
                }
                answer = pool.submit(call);
                await().atMost(Duration.ofSeconds(20)).until(() -> db.queryForObject("select count(*) from pg_locks where not granted", Integer.class) > 0);
                meanwhile.run();
            } finally {
                other.rollback();
                other.setAutoCommit(true);
            }
            return answer.get(20, TimeUnit.SECONDS);
        }
    }

    // ---- photos

    protected ResultActions upload(LoggedIn who, byte[] bytes) throws Exception {
        return send(who, multipart(PHOTOS).file(new MockMultipartFile("file", "photo.jpg", "image/jpeg", bytes)));
    }

    /** Uploads a small photo and gives its id. */
    protected String photo(LoggedIn who) throws Exception {
        return read(upload(who, TestPhotos.jpeg(40, 30)).andExpect(status().isCreated()), "$.id");
    }

    protected ResultActions discard(LoggedIn who, Object photo) throws Exception {
        return send(who, delete(PHOTOS + "/" + photo));
    }

    /** @param family {@link #MINE} or {@link #ALL} */
    protected ResultActions download(LoggedIn who, String family, Object complaint, Object photo) throws Exception {
        return fetch(who, family + "/" + complaint + "/photos/" + photo);
    }

    /** A photo that is there: really stored, and attached by hand, so that it can belong to a complaint in any state. {@code entry} null: a photo of the complaint itself. */
    protected UUID attachedPhoto(LoggedIn who, UUID complaint, UUID entry, String audience) throws Exception {
        UUID id = UUID.fromString(photo(who));
        db.update("update stored_file set status = 'ATTACHED', owner_type = ?, owner_id = ?, position = 1, attached_at = now() where id = ?", entry == null ? "COMPLAINT" : "COMPLAINT_ENTRY",
                entry == null ? complaint : entry, id);
        insert("complaint_photo", with(with(audited(who, "complaint_id", complaint, "audience", audience, "position", 1, "kind", "JPEG", "uploaded_by_member_id", who.member().getId()), "id", id), "entry_id", entry));
        db.update("update complaint set photo_count = photo_count + 1 where id = ?", complaint);
        return id;
    }

    protected String fileStatus(Object photo) {
        return db.queryForObject("select status from stored_file where id = ?::uuid", String.class, photo.toString());
    }

    protected long stateVersion(Object id) {
        return ((Number) row(id).get("state_version")).longValue();
    }

    protected Map<String, Object> row(Object id) {
        return db.queryForMap("select * from complaint where id = ?::uuid", id.toString());
    }

    protected static Instant at(Object column) {
        return ((Timestamp) column).toInstant();
    }

    /** The kinds of the history in the database, oldest first. */
    protected List<String> kinds(Object id) {
        return db.queryForList("select kind from complaint_entry where complaint_id = ?::uuid order by happened_at, created_at", String.class, id.toString());
    }

    /** The answer as text, byte for byte. */
    protected static String content(ResultActions answer) throws Exception {
        return answer.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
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
