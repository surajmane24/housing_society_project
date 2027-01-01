package com.hsp.statement;

import static com.hsp.statement.StatementsApi.API;
import static com.hsp.statement.StatementsApi.LINES;
import static com.hsp.statement.StatementsApi.body;
import static com.hsp.statement.StatementsApi.csv;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;

/** F-012.1 T-9: what a person decides about a line, and a statement that is deleted (US-6, AC-10.3; E10, E14 to E18). */
class StatementLineChangeIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired MutableClock clock;
    StatementWorld w;

    @BeforeEach
    void society() throws Exception {
        w = new StatementWorld(mvc, login, clock);
    }

    @AfterEach
    void today() {
        clock.reset();
    }

    private static String id(JsonNode l) {
        return l.get("id").asString();
    }

    private static String state(JsonNode l) {
        return l.get("state").asString();
    }

    private String share(String label, String amount) {
        return "{\"flatId\":\"" + w.flats.get(label) + "\",\"amount\":\"" + amount + "\"}";
    }

    private ResultActions choose(JsonNode l, String... shares) throws Exception {
        return w.api.put(w.treasurer, LINES + "/" + id(l) + "/flats", "{\"version\":" + l.get("version") + ",\"parts\":[" + String.join(",", shares) + "]}");
    }

    private ResultActions patch(JsonNode l, String fields) throws Exception {
        return w.api.patch(w.treasurer, LINES + "/" + id(l), "{\"version\":" + l.get("version") + "," + fields + "}");
    }

    private ResultActions aside(JsonNode l, String reason, String note) throws Exception {
        return w.api.post(w.treasurer, LINES + "/" + id(l) + "/set-aside", "{\"version\":" + l.get("version") + ",\"reason\":\"" + reason + "\"" + (note == null ? "" : ",\"note\":\"" + note + "\"") + "}");
    }

    private ResultActions back(JsonNode l) throws Exception {
        return w.api.post(w.treasurer, LINES + "/" + id(l) + "/bring-back", "{\"version\":" + l.get("version") + "}");
    }

    private static JsonNode ok(ResultActions a) throws Exception {
        return body(a.andExpect(status().isOk()));
    }

    /** AC-6.2, AC-6.7. */
    @Test
    void aFlatIsChosenAndTheChoiceIsReadByAnother() throws Exception {
        String st = w.upload(csv("03/12/2026|NEFT SOMEBODY|REF0000001|3400.00"));
        JsonNode l = w.only(st);
        assertThat(state(l)).isEqualTo("NO_MATCH");
        JsonNode done = ok(choose(l, share("A-302", "3400.00")));
        assertThat(state(done)).isEqualTo("MATCHED");
        assertThat(done.get("ticked").asBoolean()).isTrue();
        assertThat(done.get("flat").get("label").asString()).isEqualTo("A-302");
        assertThat(done.get("receivedFrom").asString()).isEqualTo("Leela Menon");
        assertThat(done.get("chosenByName").asString()).isNotBlank();
        assertThat(done.get("reasons")).isEmpty();

        LoggedIn other = login.active(w.admin.society(), Set.of(Role.TREASURER));
        JsonNode read = body(w.api.get(other, API + "/" + st + "/lines?tab=MATCHED")).get("items").get(0);
        assertThat(read).isEqualTo(done);
        w.match(st);
        assertThat(w.only(st).get("version")).as("the choice stays and nothing is saved again").isEqualTo(done.get("version"));

        JsonNode b = ok(choose(done, share("B-302", "3400.00")));
        assertThat(b.get("flat").get("label").asString()).isEqualTo("B-302");
        assertThat(b.get("receivedFrom").asString()).as("the owner follows the flat").isEqualTo("Raju Patil");
        JsonNode none = ok(w.api.delete(w.treasurer, LINES + "/" + id(b) + "/flats?version=" + b.get("version")));
        assertThat(state(none)).isEqualTo("NO_MATCH");
        assertThat(none.get("receivedFrom").isNull()).isTrue();
        assertThat(w.owner.queryForObject("select count(*) from statement_line_part where society_id = ? and deleted_at is null", Long.class, w.society())).isZero();
    }

    /** AC-6.3. */
    @Test
    void aSplitAddsUpToTheLine() throws Exception {
        String st = w.upload(csv("03/12/2026|NEFT SOMEBODY|REF0000001|1000.00"));
        JsonNode l = w.only(st);
        for (String[] wrong : new String[][] {{"600.00", "399.99"}, {"600.00", "400.01"}, {"1000.00", "1000.00"}}) {
            choose(l, share("A-301", wrong[0]), share("A-302", wrong[1])).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("LINE_PARTS_SUM")).andExpect(jsonPath("$.open").value("1000.00"));
        }
        choose(l, share("A-301", "500.00"), share("A-301", "500.00")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("parts[1].flatId"));
        choose(l, "{\"flatId\":\"" + java.util.UUID.randomUUID() + "\",\"amount\":\"1000.00\"}").andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("parts[0].flatId"));
        choose(l).andExpect(status().isBadRequest());
        for (String amount : List.of("0.00", "-1000.00", "1000.001", "", "abc", "10000000.00")) {
            choose(l, share("A-301", amount)).andExpect(status().isBadRequest());
        }
        String wing = w.api.wing(w.admin, "S");
        List<String> many = new ArrayList<>();
        for (int i = 1; i <= 11; i++) {
            w.flats.put("S-" + i, w.api.flat(w.admin, wing, "" + i));
            many.add(share("S-" + i, i <= 10 ? "100.00" : "0.01"));
        }
        choose(l, many.toArray(String[]::new)).andExpect(status().isBadRequest());

        JsonNode two = ok(choose(l, share("A-301", "600.50"), share("B-302", "399.50")));
        assertThat(state(two)).isEqualTo("MATCHED");
        assertThat(two.get("flat").isNull()).isTrue();
        assertThat(two.get("parts")).hasSize(2);
        assertThat(two.get("parts").get(1).get("flat").get("label").asString()).isEqualTo("B-302");
        assertThat(two.get("ticked").asBoolean()).isTrue();
        assertThat(body(w.api.get(w.treasurer, API + "/" + st)).get("ready").toString()).isEqualTo("{\"payments\":2,\"total\":\"1000.00\",\"flats\":2,\"needReference\":0}");

        JsonNode ten = ok(choose(two, many.subList(0, 10).toArray(String[]::new)));
        assertThat(ten.get("parts")).hasSize(10);
        assertThat(ten.get("needs").toString()).as("flats without an owner").isEqualTo("[\"RECEIVED_FROM\"]");
        assertThat(ten.get("ticked").asBoolean()).isFalse();
        JsonNode named = ok(patch(ten, "\"receivedFrom\":\" Asha Traders \""));
        assertThat(named.get("receivedFrom").asString()).isEqualTo("Asha Traders");
        assertThat(named.get("ticked").asBoolean()).isTrue();
    }

    /** AC-6.4. */
    @Test
    void aReferenceIsTypedAndBelongsToOneLine() throws Exception {
        String st = w.upload(csv("03/12/2026|UPI A-301||3500.00", "04/12/2026|UPI A-302|REF0000002|3500.00", "05/12/2026|UPI B-302||3500.00"));
        Map<Integer, JsonNode> l = w.lines(st);
        assertThat(l.get(2).get("needs").toString()).isEqualTo("[\"REFERENCE\"]");
        for (String bad : List.of("ABC", "ABC 12345", "ABC-12345", "A".repeat(36), "<b>1234567</b>", "\\u0661\\u0662\\u0663\\u0661\\u0662\\u0663")) {
            patch(l.get(2), "\"reference\":\"" + bad + "\"").andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("reference"));
        }
        patch(l.get(2), "\"reference\":\"ref0000002\"").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("LINE_REFERENCE_ON_OTHER_LINE"));
        JsonNode typed = ok(patch(l.get(2), "\"reference\":\" ref0000001 \""));
        assertThat(typed.get("referenceTyped").asString()).isEqualTo("REF0000001");
        assertThat(typed.get("ticked").asBoolean()).isTrue();
        patch(l.get(4), "\"reference\":\"REF0000001\"").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("LINE_REFERENCE_ON_OTHER_LINE"));
        // a reference that a payment of the books has: the line is that payment
        w.payByHand("B-302", "3500.00", java.time.LocalDate.of(2026, 12, 5), "REF0000009");
        assertThat(state(ok(patch(w.lines(st).get(4), "\"reference\":\"REF0000009\"")))).isEqualTo("ALREADY_RECORDED");
        JsonNode empty = ok(patch(w.lines(st).get(2), "\"reference\":\"\""));
        assertThat(empty.get("needs").toString()).isEqualTo("[\"REFERENCE\"]");
    }

    @Test
    void aNameIsTypedAndALineWaits() throws Exception {
        JsonNode l = w.only(w.upload(csv("03/12/2026|UPI A-301|REF0000001|3500.00")));
        for (String bad : List.of("x", "y".repeat(101), "Vi\\u0000jay", "Vi\\u202ejay", "a\\nb")) {
            patch(l, "\"receivedFrom\":\"" + bad + "\"").andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("receivedFrom"));
        }
        JsonNode named = ok(patch(l, "\"receivedFrom\":\"Mina Shah\""));
        assertThat(named.get("receivedFromSource").asString()).isEqualTo("TYPED");
        JsonNode moved = ok(choose(named, share("A-302", "3500.00")));
        assertThat(moved.get("receivedFrom").asString()).as("a typed name stays").isEqualTo("Mina Shah");
        JsonNode owner = ok(patch(moved, "\"receivedFrom\":\"\""));
        assertThat(owner.get("receivedFrom").asString()).isEqualTo("Leela Menon");
        JsonNode hold = ok(patch(owner, "\"hold\":true"));
        assertThat(hold.get("ticked").asBoolean()).isFalse();
        assertThat(state(hold)).isEqualTo("MATCHED");
        assertThat(ok(patch(hold, "\"hold\":false")).get("ticked").asBoolean()).isTrue();
    }

    /** AC-6.6, A-5. */
    @Test
    void aLineIsSetAsideAndBroughtBack() throws Exception {
        String st = w.upload(csv("03/12/2026|UPI A-301|REF0000001|3500.00"));
        JsonNode l = w.only(st);
        aside(l, "OTHER", null).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("note"));
        aside(l, "OTHER", "abcd").andExpect(status().isBadRequest());
        aside(l, "OTHER", "n".repeat(201)).andExpect(status().isBadRequest());
        aside(l, "NOTHING", null).andExpect(status().isBadRequest());
        back(l).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("LINE_NOT_OPEN"));
        for (String reason : List.of("INTEREST", "CASH_OR_CHEQUE_RECORDED", "PAYMENT_GATEWAY", "OTHER_INCOME", "ALREADY_RECORDED", "OTHER")) {
            l = ok(aside(l, reason, reason.equals("OTHER") ? "Sale of old doors" : null));
            assertThat(state(l)).isEqualTo("SET_ASIDE");
            assertThat(l.get("setAside").get("reason").asString()).isEqualTo(reason);
            assertThat(l.get("setAside").get("byName").asString()).isNotBlank();
            w.match(st);
            assertThat(state(w.only(st))).as("the matching leaves it alone").isEqualTo("SET_ASIDE");
            choose(l, share("A-301", "3500.00")).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("LINE_NOT_OPEN"));
            patch(l, "\"hold\":true").andExpect(status().isConflict());
            aside(l, "INTEREST", null).andExpect(status().isConflict());
            assertThat(w.openLines()).isZero();
            l = ok(back(l));
            assertThat(state(l)).isEqualTo("MATCHED");
            assertThat(l.get("setAside").isNull()).isTrue();
        }
    }

    /** 13.9, T-9: a twin that was set aside asks nothing. */
    @Test
    void settingOneTwinAsideAnswersTheOther() throws Exception {
        String one = w.upload(csv("03/12/2026|UPI A-301|REF0000001|500.00"));
        String two = w.upload(csv("05/12/2026|UPI A-301|REF0000001|500.00"));
        assertThat(state(w.only(one))).isEqualTo("CHECK");
        JsonNode aside = ok(aside(w.only(two), "ALREADY_RECORDED", null));
        assertThat(state(w.only(one))).isEqualTo("MATCHED");
        ok(back(aside));
        assertThat(state(w.only(one))).isEqualTo("CHECK");
        assertThat(state(w.only(two))).isEqualTo("CHECK");
        // another reference for one of them answers both
        ok(patch(w.only(two), "\"reference\":\"REF0000002\""));
        assertThat(state(w.only(one))).isEqualTo("MATCHED");
        assertThat(state(w.only(two))).isEqualTo("MATCHED");
    }

    /** AC-6.8: every action with the version that another person has changed. */
    @Test
    void whoeverComesSecondIsTold() throws Exception {
        String st = w.upload(csv("03/12/2026|UPI A-301|REF0000001|500.00"));
        JsonNode old = w.only(st);
        ok(patch(old, "\"hold\":false")); // nothing of the line changed, somebody was here
        for (ResultActions a : List.of(choose(old, share("A-301", "500.00")), w.api.delete(w.treasurer, LINES + "/" + id(old) + "/flats?version=" + old.get("version")), patch(old, "\"hold\":true"),
                aside(old, "INTEREST", null))) {
            a.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
        }
        JsonNode aside = ok(aside(w.only(st), "INTEREST", null));
        back(old).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
        ok(back(aside));
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            for (int round = 0; round < 10; round++) {
                JsonNode now = w.only(st);
                List<Integer> codes = new ArrayList<>();
                Callable<Integer> a = () -> choose(now, share("A-302", "500.00")).andReturn().getResponse().getStatus();
                Callable<Integer> b = () -> choose(now, share("A-301", "200.00"), share("B-302", "300.00")).andReturn().getResponse().getStatus();
                for (var f : pool.invokeAll(List.of(a, b))) {
                    codes.add(f.get());
                }
                assertThat(codes).as("round %d", round).containsExactlyInAnyOrder(200, 409);
                assertThat(w.owner.queryForObject("select sum(amount) from statement_line_part where society_id = ? and deleted_at is null", java.math.BigDecimal.class, w.society())).as("one choice").isEqualByComparingTo("500.00");
            }
        }
    }

    /** AC-10.3, D-14. */
    @Test
    void aStatementIsDeletedWithItsTexts() throws Exception {
        String kept = w.upload(csv("03/12/2026|UPI A-301|REF0000001|500.00"));
        byte[] file = csv("05/12/2026|UPI KIRAN DESAI kiran@upi A-301|REF0000001|500.00", "06/12/2026|UPI A-302|REF0000002|700.00");
        String st = w.upload(file);
        assertThat(state(w.only(kept))).isEqualTo("CHECK");
        ok(choose(w.lines(st).get(3), share("B-302", "700.00")));
        long version = body(w.api.get(w.treasurer, API + "/" + st)).get("version").asLong();
        w.api.delete(w.treasurer, API + "/" + st + "?version=" + (version + 7)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
        w.api.delete(w.treasurer, API + "/" + st + "?version=" + version).andExpect(status().isNoContent());
        w.api.get(w.treasurer, API + "/" + st).andExpect(status().isNotFound());
        assertThat(state(w.only(kept))).as("its twin is gone").isEqualTo("MATCHED");
        assertThat(w.owner.queryForObject("select count(*) from statement_line where statement_id = ?::uuid and deleted_at is not null and bank_text is null and payer_name is null and upi_id is null", Long.class, st))
                .isEqualTo(2);
        assertThat(w.owner.queryForObject("select count(*) from statement_line_part where society_id = ? and deleted_at is null", Long.class, w.society())).isZero();
        assertThat(w.owner.queryForList("select detail::text from audit_log where society_id = ? and action = 'STATEMENT_DELETED'", String.class, w.society())).containsExactly("{\"lines\": 2}");
        assertThat(w.lines(w.upload(file))).as("the same file again").hasSize(2);
    }

    /** B-120: only a few requests of a society wait for the lines, the next one is told at once. */
    @Test
    void onlyAFewWaitForTheLines() throws Exception {
        String st = w.upload(csv("03/12/2026|UPI A-301|REF0000001|500.00"));
        List<Integer> codes = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(5); java.sql.Connection held = com.hsp.common.testsupport.OwnerJdbc.dataSource().getConnection()) {
            held.setAutoCommit(false);
            held.createStatement().execute("select pg_advisory_xact_lock(hashtextextended('statement-lines:" + w.society() + "', 0))");
            java.util.concurrent.ExecutorCompletionService<Integer> all = new java.util.concurrent.ExecutorCompletionService<>(pool);
            for (int i = 0; i < 5; i++) {
                LoggedIn who = login.active(w.admin.society(), Set.of(Role.TREASURER));
                all.submit(() -> w.api.post(who, API + "/" + st + "/match", "").andReturn().getResponse().getStatus());
            }
            codes.add(all.take().get());
            codes.add(all.take().get());
            held.rollback();
            for (int i = 0; i < 3; i++) {
                codes.add(all.take().get());
            }
        }
        assertThat(codes).containsExactly(429, 429, 200, 200, 200);
    }

    @Test
    void anotherSocietyChangesNothing() throws Exception {
        String st = w.upload(csv("03/12/2026|UPI A-301|REF0000001|500.00"));
        JsonNode l = w.only(st);
        LoggedIn stranger = login.active(Set.of(Role.TREASURER));
        String path = LINES + "/" + id(l);
        w.api.put(stranger, path + "/flats", "{\"version\":1,\"parts\":[" + share("A-301", "500.00") + "]}").andExpect(status().isNotFound());
        w.api.delete(stranger, path + "/flats?version=1").andExpect(status().isNotFound());
        w.api.patch(stranger, path, "{\"version\":1,\"hold\":true}").andExpect(status().isNotFound());
        w.api.post(stranger, path + "/set-aside", "{\"version\":1,\"reason\":\"INTEREST\"}").andExpect(status().isNotFound());
        w.api.post(stranger, path + "/bring-back", "{\"version\":1}").andExpect(status().isNotFound());
        w.api.delete(stranger, API + "/" + st + "?version=0").andExpect(status().isNotFound());
        assertThat(w.only(st).get("version")).isEqualTo(l.get("version"));
        // and a flat of another society is no flat
        LoggedIn otherAdmin = login.active(stranger.society(), Set.of(Role.SOCIETY_ADMIN));
        String theirs = w.api.flat(otherAdmin, w.api.wing(otherAdmin, "A"), "301");
        choose(l, "{\"flatId\":\"" + theirs + "\",\"amount\":\"500.00\"}").andExpect(status().isBadRequest());
    }
}
