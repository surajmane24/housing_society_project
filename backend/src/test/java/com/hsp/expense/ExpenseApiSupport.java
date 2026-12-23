package com.hsp.expense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.FaultyObjectStore;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPhotos;
import com.hsp.common.time.BusinessTime;
import com.hsp.people.entity.MemberStatus;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

/** What the expense tests share: people, forms as maps (change one value, keep the rest), and the calls of design section 3. */
abstract class ExpenseApiSupport extends AbstractIntegrationTest {

    protected static final String API = "/api/v1/expenses";
    protected static final String SETTINGS = "/api/v1/expense-settings";
    protected static final String FILES = "/api/v1/expense-files";

    @Autowired protected MockMvc mvc;
    @Autowired protected TestLogin login;
    @Autowired protected FaultyObjectStore store;
    @Autowired protected Clock clock;
    protected final JdbcTemplate db = OwnerJdbc.template();
    private final JsonMapper json = JsonMapper.builder().build();

    @AfterEach
    void repairTheStore() {
        store.repair();
    }

    protected LoggedIn treasurer() {
        return login.active(Set.of(Role.TREASURER));
    }

    /** Another person of the same society, with a name of his own. */
    protected LoggedIn colleague(LoggedIn of, String name, Role... roles) {
        LoggedIn in = login.login(login.member(of.society(), TestLogin.randomMobile(), name, Set.of(roles), MemberStatus.ACTIVE), "WEB");
        return new LoggedIn(of.society(), in.person(), in.member(), in.sessionId(), in.bearer());
    }

    protected LocalDate today() {
        return BusinessTime.today(clock);
    }

    protected ResultActions saveSetting(LoggedIn who, Object approvalRequired, Long version) throws Exception {
        Map<String, Object> b = new java.util.HashMap<>();
        b.put("approvalRequired", approvalRequired);
        b.put("version", version);
        return send(who, put(SETTINGS).contentType(MediaType.APPLICATION_JSON).content(body(b)));
    }

    /** The setting written straight into the database, without the rules of E10; {@link #saveSetting} uses the endpoint. */
    protected void approval(LoggedIn of, boolean on) {
        db.update("delete from expense_settings where society_id = ?", of.society().getId());
        db.update("insert into expense_settings (id, society_id, created_at, created_by, updated_at, updated_by, approval_required) values (?, ?, now(), 'test', now(), 'test', ?)",
                UUID.randomUUID(), of.society().getId(), on);
    }

    protected ResultActions approve(LoggedIn who, String id, long version) throws Exception {
        return send(who, post(API + "/" + id + "/approve").contentType(MediaType.APPLICATION_JSON).content(body(Map.of("version", version))));
    }

    protected ResultActions reject(LoggedIn who, String id, long version, String reason) throws Exception {
        return send(who, post(API + "/" + id + "/reject").contentType(MediaType.APPLICATION_JSON).content(body(Map.of("version", version, "reason", reason))));
    }

    /** A decision written straight into the database, without the rules, audit row and message of E6 and E7 ({@link #approve}, {@link #reject}). */
    protected void decided(String id, String status, LoggedIn by) {
        String verb = status.toLowerCase();
        int n = db.update("update expense set status = ?, " + verb + "_by_member_id = ?, " + verb + "_at = now()" + ("REJECTED".equals(status) ? ", reject_reason = 'The bill is missing'" : "")
                + ", version = version + 1 where id = ?::uuid and status = 'WAITING_APPROVAL'", status, by.member().getId(), id);
        assertThat(n).isEqualTo(1);
    }

    /** A valid form; {@code changes} are name, value, name, value (null = absent). */
    protected Map<String, Object> form(Object... changes) {
        Map<String, Object> f = new java.util.HashMap<>(Map.of("expenseDate", today().toString(), "category", "REPAIRS_MAINTENANCE", "vendor", "Sharma Electricals", "amount", "12500.00",
                "description", "Pump motor rewinding, B wing", "billNumber", "SE/2026/118", "paymentMode", "CHEQUE", "paymentReference", "004512", "fileIds", List.of()));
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

    protected ResultActions create(LoggedIn who, String key, Map<String, Object> form) throws Exception {
        return send(who, post(API).header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content(body(form)));
    }

    protected ResultActions create(LoggedIn who, Map<String, Object> form) throws Exception {
        return create(who, UUID.randomUUID().toString(), form);
    }

    /** Enters a valid expense and gives its id. */
    protected String expense(LoggedIn who, Object... changes) throws Exception {
        return read(create(who, form(changes)).andExpect(status().isCreated()), "$.id");
    }

    protected ResultActions change(LoggedIn who, String id, long version, Object... changes) throws Exception {
        Map<String, Object> f = form(changes);
        f.put("version", version);
        return send(who, put(API + "/" + id).contentType(MediaType.APPLICATION_JSON).content(body(f)));
    }

    protected ResultActions cancel(LoggedIn who, String id, long version, String reason) throws Exception {
        return send(who, post(API + "/" + id + "/cancel").contentType(MediaType.APPLICATION_JSON).content(body(Map.of("version", version, "reason", reason))));
    }

    protected ResultActions fetch(LoggedIn who, String path) throws Exception {
        return send(who, get(path));
    }

    protected ResultActions upload(LoggedIn who, String name, String type, byte[] bytes) throws Exception {
        var request = multipart(FILES).file(new MockMultipartFile("file", name, type, bytes));
        return mvc.perform(who == null ? request : request.header("Authorization", who.bearer()));
    }

    /** Uploads a small PDF, each time another one, and gives its id. */
    protected String pdf(LoggedIn who) throws Exception {
        return read(upload(who, "bill.pdf", "application/pdf", TestPhotos.pdf(UUID.randomUUID().toString())).andExpect(status().isCreated()), "$.id");
    }

    protected ResultActions discard(LoggedIn who, String fileId) throws Exception {
        return send(who, delete(FILES + "/" + fileId));
    }

    protected ResultActions download(LoggedIn who, String expense, String fileId) throws Exception {
        return fetch(who, API + "/" + expense + "/files/" + fileId);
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
        return db.queryForMap("select * from expense where id = ?::uuid", id);
    }

    protected int count(String table, LoggedIn of) {
        return db.queryForObject("select count(*) from " + table + " where society_id = ?", Integer.class, of.society().getId());
    }

    protected String fileStatus(String fileId) {
        return db.queryForObject("select status from stored_file where id = ?::uuid", String.class, fileId);
    }

    /** The audit rows of the society about expenses, oldest first: action, target_id, actor, detail. */
    protected List<Map<String, Object>> audit(LoggedIn of) {
        return db.queryForList("select action, target_type, target_id::text as target_id, actor, detail::text as detail from audit_log where society_id = ? and action like 'EXPENSE%'"
                + " order by occurred_at, id", of.society().getId());
    }

    /** Both calls at the same moment. */
    protected static <T> List<T> both(Callable<T> a, Callable<T> b) throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            CountDownLatch go = new CountDownLatch(1);
            List<Future<T>> started = java.util.stream.Stream.of(a, b).map(c -> pool.submit(() -> {
                go.await();
                return c.call();
            })).toList();
            go.countDown();
            return List.of(started.get(0).get(), started.get(1).get());
        }
    }
}
