package com.hsp.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.time.BusinessTime;
import com.hsp.people.entity.MemberStatus;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

/** What the notice tests share: people, forms as maps (change one value, keep the rest), and the calls of design section 3. */
abstract class NoticeApiSupport extends AbstractIntegrationTest {

    protected static final String API = "/api/v1/notices";
    protected static final String ALL = "/api/v1/all-notices";
    private static final String AUDIT = "created_at, created_by, updated_at, updated_by";
    private static final String NOW = "now(), 'test', now(), 'test'";

    @Autowired protected MockMvc mvc;
    @Autowired protected TestLogin login;
    @Autowired protected MutableClock clock;
    protected final JdbcTemplate db = OwnerJdbc.template();
    private final JsonMapper json = JsonMapper.builder().build();

    @AfterEach
    void theRealTimeAgain() {
        clock.reset();
    }

    /** A Committee member of a new society: a manager of notices. */
    protected LoggedIn manager() {
        return login.active(Set.of(Role.COMMITTEE_MEMBER));
    }

    /** Another person of the same society. A resident has no flat link yet: {@link #link}. */
    protected LoggedIn person(LoggedIn of, String name, Role... roles) {
        LoggedIn in = login.login(login.member(of.society(), TestLogin.randomMobile(), name, Set.of(roles), MemberStatus.ACTIVE), "WEB");
        return new LoggedIn(of.society(), in.person(), in.member(), in.sessionId(), in.bearer());
    }

    /** The same person with a new token: a token lives 10 minutes, so this is needed after the clock moved. */
    protected LoggedIn again(LoggedIn who) {
        LoggedIn in = login.login(who.member(), "WEB");
        return new LoggedIn(who.society(), in.person(), in.member(), in.sessionId(), in.bearer());
    }

    protected LocalDate today() {
        return BusinessTime.today(clock);
    }

    /** A valid form of a draft; {@code changes} are name, value, name, value (null = absent). */
    protected Map<String, Object> form(Object... changes) {
        Map<String, Object> f = new HashMap<>(Map.of("title", "Water supply off", "category", "WATER_ELECTRICITY", "text", "No water on Sunday\nfrom 10 to 12.", "fileIds", List.of(),
                "publish", false, "urgent", false, "pinned", false));
        for (int i = 0; i < changes.length; i += 2) {
            if (changes[i + 1] == null) {
                f.remove((String) changes[i]);
            } else {
                f.put((String) changes[i], changes[i + 1]);
            }
        }
        return f;
    }

    protected String body(Map<String, Object> value) {
        return json.writeValueAsString(value);
    }

    protected ResultActions send(LoggedIn who, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(who == null ? request : request.header("Authorization", who.bearer()));
    }

    protected ResultActions postTo(LoggedIn who, String path, Map<String, Object> body) throws Exception {
        return send(who, post(path).contentType(MediaType.APPLICATION_JSON).content(body(body)));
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

    /** A new flat of the society, written straight into the database. */
    protected UUID flat(LoggedIn of) {
        return newFlat(of);
    }

    static UUID newFlat(LoggedIn of) {
        JdbcTemplate db = OwnerJdbc.template();
        UUID wing = UUID.randomUUID();
        UUID flat = UUID.randomUUID();
        db.update("insert into wing (id, society_id, " + AUDIT + ", code) values (?, ?, " + NOW + ", ?)", wing, of.society().getId(), "W" + wing.toString().substring(0, 6));
        db.update("insert into flat (id, society_id, " + AUDIT + ", wing_id, number, floor, type, use, area, owner_lives_here) values (?, ?, " + NOW
                + ", ?, '1', 1, 'TWO_BHK', 'RESIDENTIAL', 850.00, true)", flat, of.society().getId(), wing);
        return flat;
    }

    /** A current link of the person to the flat; the role of the person stays as it is. */
    protected void link(LoggedIn who, UUID flat, String relation, LocalDate movedIn) {
        newLink(who, flat, relation, "TENANT".equals(relation) && movedIn == null ? today() : movedIn);
    }

    static void newLink(LoggedIn who, UUID flat, String relation, LocalDate movedIn) {
        JdbcTemplate db = OwnerJdbc.template();
        boolean tenant = "TENANT".equals(relation);
        UUID tenancy = tenant ? UUID.randomUUID() : null;
        if (tenant) {
            db.update("insert into tenancy (id, society_id, " + AUDIT + ", flat_id, moved_in_on) values (?, ?, " + NOW + ", ?, ?)", tenancy, who.society().getId(), flat, movedIn);
        }
        db.update("insert into flat_link (id, society_id, " + AUDIT + ", flat_id, member_id, tenancy_id, relation, household, family_relation, moved_in_on) values (?, ?, " + NOW + ", ?, ?, ?, ?, ?, ?, ?)",
                UUID.randomUUID(), who.society().getId(), flat, who.member().getId(), tenancy, relation, tenant ? "TENANT" : "OWNER", "FAMILY".equals(relation) ? "SPOUSE" : null, movedIn);
    }

    /** The person moved out of this flat; the role stays, so only the link can refuse them. */
    protected void moveOut(LoggedIn who, UUID flat) {
        assertThat(db.update("update flat_link set moved_out_on = coalesce(moved_in_on, current_date), end_reason = 'MOVED_OUT' where member_id = ? and flat_id = ?", who.member().getId(), flat)).isEqualTo(1);
    }

    /** An owner with a current flat of their own. */
    protected LoggedIn owner(LoggedIn of, String name) {
        LoggedIn o = person(of, name, Role.OWNER);
        link(o, flat(of), "OWNER", null);
        return o;
    }

    protected ResultActions open(LoggedIn who, String id) throws Exception {
        return fetch(who, API + "/" + id);
    }

    protected List<Map<String, Object>> receipts(String id) {
        return db.queryForList("select * from notice_read where notice_id = ?::uuid order by first_read_at", id);
    }

    protected ResultActions remove(LoggedIn who, String id, long version) throws Exception {
        return send(who, delete(API + "/" + id).param("version", String.valueOf(version)));
    }

    /** {@code query} are name, value, name, value: encoded, so {@code %} arrives as {@code %}. */
    protected ResultActions fetch(LoggedIn who, String path, String... query) throws Exception {
        MockHttpServletRequestBuilder request = get(path);
        for (int i = 0; i < query.length; i += 2) {
            request.param(query[i], query[i + 1]);
        }
        return send(who, request);
    }

    protected List<String> titles(LoggedIn who, String path, String... query) throws Exception {
        return read(fetch(who, path, query).andExpect(status().isOk()), "$.items[*].title");
    }

    protected static <T> T read(ResultActions answer, String path) throws Exception {
        return JsonPath.read(answer.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8), path);
    }

    protected static ResultActions refused(ResultActions answer, int status, String code) throws Exception {
        return answer.andExpect(status().is(status)).andExpect(jsonPath("$.code").value(code));
    }

    /** 400 with exactly these fields. */
    protected static void invalid(ResultActions answer, String... fields) throws Exception {
        refused(answer, 400, "VALIDATION_FAILED");
        List<String> found = read(answer, "$.fieldErrors[*].field");
        assertThat(found).containsExactlyInAnyOrder(fields);
    }

    protected Map<String, Object> row(String id) {
        return db.queryForMap("select * from notice where id = ?::uuid", id);
    }

    protected int count(String table, LoggedIn of) {
        return db.queryForObject("select count(*) from " + table + " where society_id = ?", Integer.class, of.society().getId());
    }

    /** The audit rows of the society about notices, oldest first: action, target_type, target_id, actor, detail. */
    protected List<Map<String, Object>> audit(LoggedIn of) {
        return db.queryForList("select action, target_type, target_id::text as target_id, actor, detail::text as detail from audit_log where society_id = ? and action like 'NOTICE%'"
                + " order by occurred_at, id", of.society().getId());
    }

    protected List<Object> actions(LoggedIn of) {
        return audit(of).stream().map(r -> r.get("action")).toList();
    }

    /** Both calls at the same moment. */
    protected static <T> List<T> both(Callable<T> a, Callable<T> b) throws Exception {
        return together(List.of(a, b));
    }

    protected static <T> List<T> together(List<Callable<T>> calls) throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(calls.size())) {
            CountDownLatch go = new CountDownLatch(1);
            List<Future<T>> started = calls.stream().map(c -> pool.submit(() -> {
                go.await();
                return c.call();
            })).toList();
            go.countDown();
            List<T> out = new java.util.ArrayList<>();
            for (Future<T> f : started) {
                out.add(f.get());
            }
            return out;
        }
    }
}
