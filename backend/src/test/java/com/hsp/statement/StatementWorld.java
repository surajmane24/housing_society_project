package com.hsp.statement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * The made-up society of the sample on 15-Dec-2026: flats A-301, A-302 and B-302, each with its owner and a bill of 3,500.00, and a bank account that ends in 4321. Whoever
 * uses it calls {@code clock.reset()} afterwards.
 */
public final class StatementWorld {

    public static final LocalDate TODAY = LocalDate.of(2026, 12, 15);

    public final StatementsApi api;
    public final LoggedIn admin;
    public final LoggedIn treasurer;
    public final Map<String, String> flats = new LinkedHashMap<>();
    public final Map<String, Member> owners = new LinkedHashMap<>();
    public final String account;
    public final JdbcTemplate owner = OwnerJdbc.template();
    private final TestLogin login;

    public StatementWorld(MockMvc mvc, TestLogin login, MutableClock clock) throws Exception {
        clock.setToday(TODAY);
        this.login = login;
        this.api = new StatementsApi(mvc);
        this.admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        this.treasurer = login.active(admin.society(), Set.of(Role.TREASURER));
        String a = api.wing(admin, "A");
        String b = api.wing(admin, "B");
        add("A-301", api.flat(admin, a, "301"), "Vijay Kulkarni");
        add("A-302", api.flat(admin, a, "302"), "Leela Menon");
        add("B-302", api.flat(admin, b, "302"), "Raju Patil");
        api.head(admin, "Maintenance", "FIXED_PER_FLAT", "ALL_FLATS", 1, "3500.00", "3500.00", null);
        YearMonth month = YearMonth.from(TODAY);
        api.put(admin, "/api/v1/billing-settings", "{\"autoBilling\":false,\"firstBillingMonth\":\"" + month + "\",\"billDay\":1,\"dueDays\":15,\"billNote\":null,\"version\":null}").andExpect(status().isOk());
        api.post(admin, "/api/v1/bill-runs", "{\"month\":\"" + month + "\"}").andExpect(status().isCreated());
        this.account = api.account(treasurer, "Current account");
    }

    private void add(String label, String flat, String name) throws Exception {
        flats.put(label, flat);
        owners.put(label, own(flat, name, "2018-01-01"));
    }

    public Member person(String name, Role role) {
        return login.member(admin.society(), TestLogin.randomMobile(), name, Set.of(role), MemberStatus.ACTIVE);
    }

    public Member own(String flat, String name, String since) throws Exception {
        Member m = person(name, Role.OWNER);
        api.post(admin, "/api/v1/flats/" + flat + "/owners", "{\"person\":" + StatementsApi.existing(m.getId()) + ",\"ownerSince\":\"" + since + "\",\"flatVersion\":" + api.flatVersion(admin, flat) + "}")
                .andExpect(status().isCreated());
        return m;
    }

    public UUID society() {
        return admin.society().getId();
    }

    public String billNumber(String label) {
        return owner.queryForObject("select bill_number from bill where flat_id = ?::uuid", String.class, flats.get(label));
    }

    /** The sample with the real number of the bill of A-301 in line 10. */
    public byte[] sample() throws IOException {
        return new String(StatementsApi.sample("csv"), StandardCharsets.UTF_8).replace("2026-27/000123", billNumber("A-301")).getBytes(StandardCharsets.UTF_8);
    }

    public String upload(byte[] file) throws Exception {
        return api.upload(treasurer, account, file).get("id").asString();
    }

    public JsonNode match(String statement) throws Exception {
        return StatementsApi.body(api.post(treasurer, StatementsApi.API + "/" + statement + "/match", "").andExpect(status().isOk()));
    }

    /** Every line of the statement, by its row in the file. */
    public Map<Integer, JsonNode> lines(String statement) throws Exception {
        Map<Integer, JsonNode> out = new java.util.TreeMap<>();
        for (String tab : new String[] {"MATCHED", "CHECK", "NO_MATCH", "DONE", "SET_ASIDE"}) {
            StatementsApi.body(api.get(treasurer, StatementsApi.API + "/" + statement + "/lines?size=100&tab=" + tab).andExpect(status().isOk())).get("items").forEach(l -> out.put(l.get("rowNumber").asInt(), l));
        }
        return out;
    }

    /** The one line of a statement with one line. */
    public JsonNode only(String statement) throws Exception {
        Map<Integer, JsonNode> all = lines(statement);
        if (all.size() != 1) {
            throw new AssertionError("not one line but " + all.size());
        }
        return all.values().iterator().next();
    }

    public long openLines() throws Exception {
        return StatementsApi.body(api.get(treasurer, StatementsApi.API + "/open-count").andExpect(status().isOk())).get("openLines").asLong();
    }

    /** A payment that a person typed; its id. */
    public String payByHand(String label, String amount, LocalDate on, String reference) throws Exception {
        return StatementsApi.read(api.pay(treasurer, StatementsApi.form(flats.get(label), amount, "UPI", on, reference, null, null, null, "Somebody", null)).andExpect(status().isCreated()), "$.payment.id");
    }

    public static String stamp(JsonNode summary) {
        return "{\"payments\":" + summary.get("payments") + ",\"total\":" + summary.get("total") + ",\"stamp\":" + summary.get("stamp") + "}";
    }

    public JsonNode summary(String statement) throws Exception {
        return StatementsApi.body(api.get(treasurer, StatementsApi.API + "/" + statement + "/record-summary").andExpect(status().isOk()));
    }

    public ResultActions start(LoggedIn who, String statement, String key, String confirmed) throws Exception {
        return api.post(who, StatementsApi.API + "/" + statement + "/record-runs", key, confirmed);
    }

    /** Looks, confirms what is there, and starts; the id of the run. */
    public String run(LoggedIn who, String statement) throws Exception {
        match(statement);
        return StatementsApi.body(start(who, statement, UUID.randomUUID().toString(), stamp(summary(statement))).andExpect(status().isCreated())).get("id").asString();
    }

    public ResultActions next(LoggedIn who, String run) throws Exception {
        return api.post(who, StatementsApi.RUNS + "/" + run + "/next", "");
    }

    /** Presses "Record" and goes on to the end; the last answer, with the results of every step in {@code results}. */
    public JsonNode record(String statement) throws Exception {
        String run = run(treasurer, statement);
        ArrayNode results = StatementsApi.JSON.createArrayNode();
        for (int i = 0; i < 300; i++) {
            JsonNode step = StatementsApi.body(next(treasurer, run).andExpect(status().isOk()));
            step.get("results").forEach(results::add);
            if (step.get("finished").asBoolean()) {
                ((ObjectNode) step).set("results", results);
                return step;
            }
        }
        throw new AssertionError("the run does not end");
    }

    /** What must be true whatever happened: a payment for a part and a part for a payment, and never more than the amount of a line. */
    public void booksAreRight() {
        assertThat(owner.queryForList("select p.id from payment p where p.society_id = ? and p.received_from <> 'Somebody' and not exists"
                + " (select 1 from statement_line_part s where s.payment_id = p.id and s.amount = p.amount and s.flat_id = p.flat_id)", UUID.class, society())).as("a payment without a line").isEmpty();
        assertThat(owner.queryForList("select l.id from statement_line l where l.society_id = ? and l.recorded_amount <> coalesce((select sum(p.amount) from statement_line_part s join payment p"
                + " on p.id = s.payment_id where s.line_id = l.id and s.status in ('RECORDED', 'REVERSED_FAILED')), 0)", UUID.class, society())).as("a line that says something else than its payments").isEmpty();
        assertThat(owner.queryForList("select id from statement_line where society_id = ? and (state = 'RECORDED') <> (recorded_amount = amount)", UUID.class, society())).as("a half recorded line").isEmpty();
    }

    public long payments() {
        return owner.queryForObject("select count(*) from payment where society_id = ? and received_from <> 'Somebody'", Long.class, society());
    }

    public void reverse(String payment, String kind) throws Exception {
        long version = StatementsApi.body(api.get(treasurer, "/api/v1/payments/" + payment)).get("version").asLong();
        api.post(treasurer, "/api/v1/payments/" + payment + "/reverse", "{\"kind\":\"" + kind + "\",\"reason\":\"Typed for the wrong flat\",\"version\":" + version + "}").andExpect(status().isOk());
    }
}
