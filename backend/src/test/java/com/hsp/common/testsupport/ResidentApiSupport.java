package com.hsp.common.testsupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.time.BusinessTime;
import com.hsp.people.entity.MemberStatus;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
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
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

/**
 * What the API tests of the modules for residents share (notices, complaints): people of one society, flats and links written straight into the database,
 * the time in India, requests and answers, and many calls at the same moment. A module adds its own calls in a subclass.
 */
public abstract class ResidentApiSupport extends AbstractIntegrationTest {

    private static final String AUDIT = "created_at, created_by, updated_at, updated_by";
    private static final String NOW = "now(), 'test', now(), 'test'";

    @Autowired protected MockMvc mvc;
    @Autowired protected TestLogin login;
    @Autowired protected MutableClock clock;
    protected final JdbcTemplate db = OwnerJdbc.template();
    protected final JsonMapper json = JsonMapper.builder().build();

    @AfterEach
    void theRealTimeAgain() {
        clock.reset();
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

    /** Moves the clock; a token lives 10 minutes, so {@link #again} is needed after a larger step. */
    protected void timeInIndia(LocalDate day, String time) {
        clock.advance(Duration.between(clock.instant(), day.atTime(LocalTime.parse(time)).atZone(BusinessTime.ASIA_KOLKATA).toInstant()));
    }

    protected LocalDate today() {
        return BusinessTime.today(clock);
    }

    /** A copy of a valid form or row with {@code changes}: name, value, name, value (null = absent). */
    protected static Map<String, Object> with(Map<String, Object> valid, Object... changes) {
        Map<String, Object> f = new LinkedHashMap<>(valid);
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

    protected ResultActions send(LoggedIn who, AbstractMockHttpServletRequestBuilder<?> request) throws Exception {
        return mvc.perform(who == null ? request : request.header("Authorization", who.bearer()));
    }

    protected ResultActions postTo(LoggedIn who, String path, Map<String, Object> body) throws Exception {
        return send(who, post(path).contentType(MediaType.APPLICATION_JSON).content(body(body)));
    }

    /** A new flat of the society, written straight into the database. */
    protected UUID flat(LoggedIn of) {
        return newFlat(of);
    }

    public static UUID newFlat(LoggedIn of) {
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

    public static void newLink(LoggedIn who, UUID flat, String relation, LocalDate movedIn) {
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

    /** {@code query} are name, value, name, value: encoded, so {@code %} arrives as {@code %}. */
    protected ResultActions fetch(LoggedIn who, String path, String... query) throws Exception {
        MockHttpServletRequestBuilder request = get(path);
        for (int i = 0; i < query.length; i += 2) {
            request.param(query[i], query[i + 1]);
        }
        return send(who, request);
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

    protected int count(String table, LoggedIn of) {
        return db.queryForObject("select count(*) from " + table + " where society_id = ?", Integer.class, of.society().getId());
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
