package com.hsp.notice;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.FaultyObjectStore;
import com.hsp.common.testsupport.ResidentApiSupport;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPhotos;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

/** What the notice tests share: forms as maps (change one value, keep the rest), and the calls of design section 3. People and flats: {@link ResidentApiSupport}. */
abstract class NoticeApiSupport extends ResidentApiSupport {

    protected static final String API = "/api/v1/notices";
    protected static final String ALL = "/api/v1/all-notices";
    protected static final String FILES = "/api/v1/notice-files";

    @Autowired protected FaultyObjectStore store;

    @AfterEach
    void aWorkingStoreAgain() {
        store.repair();
    }

    /** A Committee member of a new society: a manager of notices. */
    protected LoggedIn manager() {
        return login.active(Set.of(Role.COMMITTEE_MEMBER));
    }

    /** A valid form of a draft; {@code changes} are name, value, name, value (null = absent). */
    protected Map<String, Object> form(Object... changes) {
        return with(Map.of("title", "Water supply off", "category", "WATER_ELECTRICITY", "text", "No water on Sunday\nfrom 10 to 12.", "fileIds", List.of(),
                "publish", false, "urgent", false, "pinned", false), changes);
    }

    protected ResultActions create(LoggedIn who, String key, Map<String, Object> form) throws Exception {
        return send(who, post(API).header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content(body(form)));
    }

    protected ResultActions create(LoggedIn who, Map<String, Object> form) throws Exception {
        return create(who, UUID.randomUUID().toString(), form);
    }

    /** Saves a valid draft and gives its id. */
    protected String draft(LoggedIn who, Object... changes) throws Exception {
        return read(create(who, form(changes)).andExpect(status().isCreated()), "$.id");
    }

    protected ResultActions change(LoggedIn who, String id, long version, Object... changes) throws Exception {
        Map<String, Object> f = form(changes);
        f.keySet().removeAll(Set.of("publish", "urgent", "pinned"));
        f.put("version", version);
        return send(who, put(API + "/" + id).contentType(MediaType.APPLICATION_JSON).content(body(f)));
    }

    /** Saves and publishes a valid notice in one step (version 0) and gives its id. */
    protected String published(LoggedIn who, Object... changes) throws Exception {
        Map<String, Object> f = form(changes);
        f.put("publish", true);
        return read(create(who, f).andExpect(status().isCreated()), "$.id");
    }

    protected ResultActions publish(LoggedIn who, String id, long version, boolean urgent) throws Exception {
        return postTo(who, API + "/" + id + "/publish", Map.of("version", version, "urgent", urgent));
    }

    protected ResultActions pin(LoggedIn who, String id, long version) throws Exception {
        return postTo(who, API + "/" + id + "/pin", Map.of("version", version));
    }

    protected ResultActions unpin(LoggedIn who, String id, long version) throws Exception {
        return postTo(who, API + "/" + id + "/unpin", Map.of("version", version));
    }

    protected ResultActions withdraw(LoggedIn who, String id, long version, String reason) throws Exception {
        return postTo(who, API + "/" + id + "/withdraw", Map.of("version", version, "reason", reason));
    }

    protected ResultActions open(LoggedIn who, String id) throws Exception {
        return fetch(who, API + "/" + id);
    }

    protected ResultActions upload(LoggedIn who, String name, String type, byte[] bytes) throws Exception {
        return send(who, multipart(FILES).file(new MockMultipartFile("file", name, type, bytes)));
    }

    /** Uploads a small PDF, each time another one, and gives its id. */
    protected String pdf(LoggedIn who) throws Exception {
        return read(upload(who, "circular.pdf", "application/pdf", TestPhotos.pdf(UUID.randomUUID().toString())).andExpect(status().isCreated()), "$.id");
    }

    protected String picture(LoggedIn who) throws Exception {
        return read(upload(who, "tank.jpg", "image/jpeg", TestPhotos.jpeg(40, 30)).andExpect(status().isCreated()), "$.id");
    }

    protected ResultActions discard(LoggedIn who, String fileId) throws Exception {
        return send(who, delete(FILES + "/" + fileId));
    }

    protected ResultActions download(LoggedIn who, String notice, String fileId) throws Exception {
        return fetch(who, API + "/" + notice + "/files/" + fileId);
    }

    protected ResultActions removeFile(LoggedIn who, String notice, String fileId, long version) throws Exception {
        return send(who, delete(API + "/" + notice + "/files/" + fileId).param("version", String.valueOf(version)));
    }

    protected String fileStatus(String fileId) {
        return db.queryForObject("select status from stored_file where id = ?::uuid", String.class, fileId);
    }

    protected List<Map<String, Object>> receipts(String id) {
        return db.queryForList("select * from notice_read where notice_id = ?::uuid order by first_read_at", id);
    }

    protected ResultActions remove(LoggedIn who, String id, long version) throws Exception {
        return send(who, delete(API + "/" + id).param("version", String.valueOf(version)));
    }

    protected List<String> titles(LoggedIn who, String path, String... query) throws Exception {
        return read(fetch(who, path, query).andExpect(status().isOk()), "$.items[*].title");
    }

    protected Map<String, Object> row(String id) {
        return db.queryForMap("select * from notice where id = ?::uuid", id);
    }

    /** The audit rows of the society about notices, oldest first: action, target_type, target_id, actor, detail. */
    protected List<Map<String, Object>> audit(LoggedIn of) {
        return db.queryForList("select action, target_type, target_id::text as target_id, actor, detail::text as detail from audit_log where society_id = ? and action like 'NOTICE%'"
                + " order by occurred_at, id", of.society().getId());
    }

    protected List<Object> actions(LoggedIn of) {
        return audit(of).stream().map(r -> r.get("action")).toList();
    }
}
