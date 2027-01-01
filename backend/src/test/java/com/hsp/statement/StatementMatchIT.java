package com.hsp.statement;

import static com.hsp.statement.StatementsApi.API;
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
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;

/** F-012.1 T-8: the lines with the data of the society, E8, E9, E11 to E13 and E19 (US-4, US-5, US-6, US-10). */
class StatementMatchIT extends AbstractIntegrationTest {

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

    private static String state(JsonNode line) {
        return line.get("state").asString();
    }

    private static String why(JsonNode line) {
        return line.get("known") == null || line.get("known").isNull() ? null : line.get("known").get("why").asString();
    }

    private static String flat(JsonNode line) {
        return line.get("flat") == null || line.get("flat").isNull() ? null : line.get("flat").get("label").asString();
    }

    /** The worked example of design 5.4, each line as {@code expected.json} says it, written before any code. */
    @Test
    void everyLineOfTheSampleIsWhatTheWorkedExampleSays() throws Exception {
        String id = w.upload(w.sample());
        Map<Integer, JsonNode> lines = w.lines(id);
        JsonNode expected = StatementsApi.JSON.readTree(Files.readString(Path.of("../packages/shared/test-fixtures/bank-statement/expected.json"))).get("lines");
        assertThat(lines).hasSize(13);
        for (JsonNode e : expected) {
            JsonNode l = lines.get(e.get("rowNumber").asInt());
            String at = "line " + e.get("line");
            assertThat(l).as(at).isNotNull();
            assertThat(state(l)).as(at).isEqualTo(e.get("state").asString());
            assertThat(flat(l)).as(at).isEqualTo(e.get("flat").isNull() ? null : e.get("flat").asString());
            assertThat(l.get("ticked").asBoolean()).as(at).isEqualTo(e.get("ticked").asBoolean());
            assertThat(l.get("amount").asString()).as(at).isEqualTo(e.get("moneyIn").asString());
            List<String> signs = new ArrayList<>();
            l.get("reasons").forEach(r -> signs.add(flat(l) + " " + r.get("sign").asString()));
            l.get("suggestions").forEach(s -> s.get("reasons").forEach(r -> signs.add(s.get("flat").get("label").asString() + " " + r.get("sign").asString())));
            List<String> right = new ArrayList<>();
            e.get("signs").forEach(s -> s.get("signs").forEach(x -> right.add(s.get("flat").asString() + " " + x.asString())));
            assertThat(signs).as(at).containsExactlyInAnyOrderElementsOf(right);
        }
        // what the signs found, what is missing, and the owner as "received from" (D-11)
        assertThat(lines.get(9).get("reasons").toString()).isEqualTo("[{\"sign\":\"FLAT_LABEL\",\"detail\":\"A-302\"}]");
        assertThat(lines.get(9).get("receivedFrom").asString()).isEqualTo("Leela Menon");
        assertThat(lines.get(9).get("receivedFromSource").asString()).isEqualTo("OWNER");
        assertThat(lines.get(9).get("needs")).isEmpty();
        assertThat(lines.get(12).get("suggestions").get(0).get("reasons").get(0).get("detail").asString()).isEqualTo("302");
        assertThat(lines.get(12).get("needs").toString()).isEqualTo("[\"FLAT\"]");
        assertThat(lines.get(14).get("chequeNumber").asString()).isEqualTo("004512");
        assertThat(lines.get(14).get("needs")).isEmpty();
        assertThat(lines.get(17).get("needs").toString()).isEqualTo("[\"REFERENCE\"]");
        assertThat(lines.get(19).get("reasons").get(0).get("detail").asString()).isEqualTo(w.billNumber("A-301"));
        // AC-5.7
        assertThat(lines.get(9).get("effect").toString()).isEqualTo("{\"duesNow\":\"3500.00\",\"kind\":\"SETTLES\",\"amount\":\"0.00\"}");
        assertThat(lines.get(17).get("effect").toString()).isEqualTo("{\"duesNow\":\"3500.00\",\"kind\":\"LEAVES_OPEN\",\"amount\":\"2500.00\"}");
        assertThat(lines.get(19).get("effect").get("kind").asString()).isEqualTo("SETTLES");

        JsonNode s = body(w.api.get(w.treasurer, API + "/" + id).andExpect(status().isOk()));
        assertThat(s.get("counts").toString()).isEqualTo("{\"matched\":5,\"check\":5,\"noMatch\":3,\"done\":0,\"setAside\":0,\"recorded\":0,\"alreadyRecorded\":0,\"open\":13}");
        assertThat(s.get("ready").toString()).isEqualTo("{\"payments\":3,\"total\":\"10500.00\",\"flats\":3,\"needReference\":2}");
        assertThat(w.openLines()).isEqualTo(13);
    }

    @Test
    void twoLinesForOneFlatAreCountedOneAfterTheOther() throws Exception {
        String id = w.upload(csv("08/12/2026|MAINT A-301|REF0000002|2000.00", "07/12/2026|MAINT A-301|REF0000001|2000.00", "09/12/2026|MAINT A-301|REF0000003|2000.00"));
        Map<Integer, JsonNode> l = w.lines(id);
        assertThat(l.get(3).get("effect").toString()).as("the oldest").contains("LEAVES_OPEN", "1500.00");
        assertThat(l.get(2).get("effect").toString()).contains("ADVANCE", "\"500.00\"");
        assertThat(l.get(4).get("effect").toString()).contains("ADVANCE", "\"2000.00\"");
    }

    @Test
    void theTabsAreSearchedInPayerTextReferenceAndFlat() throws Exception {
        String id = w.upload(w.sample());
        for (String[] c : new String[][] {{"CHECK", "raju patil", "1"}, {"CHECK", "meena", "1"}, {"MATCHED", "633700000001", "1"}, {"MATCHED", "b-302", "1"}, {"MATCHED", "a-30", "4"}, {"MATCHED", "%", "0"},
                {"MATCHED", "_", "0"}, {"NO_MATCH", "GATEWAY", "1"}, {"DONE", "", "0"}, {"SET_ASIDE", "", "0"}, {"CHECK", "", "5"}}) {
            w.api.get(w.treasurer, API + "/" + id + "/lines?tab=" + c[0] + "&search=" + c[1]).andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalItems").value(Integer.parseInt(c[2])));
        }
        w.api.get(w.treasurer, API + "/" + id + "/lines?tab=MATCHED&sort=amount,desc&size=2").andExpect(jsonPath("$.items.length()").value(2)).andExpect(jsonPath("$.totalItems").value(5))
                .andExpect(jsonPath("$.items[0].amount").value("3500.00"));
        w.api.get(w.treasurer, API + "/" + id + "/lines?tab=MATCHED&page=4&size=1").andExpect(jsonPath("$.items[0].rowNumber").value(19));
        for (String bad : List.of("", "?tab=X", "?tab=CHECK&search=" + "x".repeat(41), "?tab=CHECK&sort=bankText", "?tab=CHECK&size=101")) {
            w.api.get(w.treasurer, API + "/" + id + "/lines" + bad).andExpect(status().isBadRequest());
        }
    }

    /** AC-4.3, AC-4.7, A-4: a payment that a person typed is found at the next look, and when it is gone the line is open again. */
    @Test
    void aPaymentTypedByHandHidesTheLineAndOpensItWhenItIsReversed() throws Exception {
        String id = w.upload(csv("03/12/2026|UPI SUNITA A-302|REF0000001|3500.00"));
        assertThat(state(w.only(id))).isEqualTo("MATCHED");
        String payment = w.payByHand("A-302", "3500.00", LocalDate.of(2026, 12, 4), "REF0000001");
        assertThat(state(w.only(id))).as("only at the next look").isEqualTo("MATCHED");
        assertThat(w.match(id).get("counts").get("alreadyRecorded").asInt()).isEqualTo(1);
        JsonNode l = w.only(id);
        assertThat(state(l)).isEqualTo("ALREADY_RECORDED");
        assertThat(why(l)).isEqualTo("SAME_REFERENCE");
        assertThat(l.get("known").get("receiptNumber").asString()).isNotBlank();
        assertThat(l.get("known").get("flatLabel").asString()).isEqualTo("A-302");
        assertThat(l.get("ticked").asBoolean()).isFalse();
        assertThat(w.openLines()).isZero();
        assertThat(w.owner.queryForObject("select known_payment_id::text from statement_line where society_id = ?", String.class, w.society())).isEqualTo(payment);

        w.reverse(payment, "ENTERED_BY_MISTAKE");
        w.match(id);
        assertThat(state(w.only(id))).isEqualTo("MATCHED");
        assertThat(w.owner.queryForObject("select known_payment_id::text from statement_line where society_id = ?", String.class, w.society())).isNull();
        // typed again for another flat: the money is in the books again
        w.payByHand("B-302", "3500.00", LocalDate.of(2026, 12, 3), "REF0000001");
        w.match(id);
        assertThat(state(w.only(id))).isEqualTo("ALREADY_RECORDED");
        assertThat(w.only(id).get("known").get("flatLabel").asString()).isEqualTo("B-302");
    }

    @Test
    void otherPaymentsOfTheBooksAsk() throws Exception {
        w.payByHand("A-301", "500.00", LocalDate.of(2026, 12, 3), "REF0000001");
        w.payByHand("A-301", "700.00", LocalDate.of(2026, 11, 20), "REF0000002");
        w.payByHand("A-302", "900.00", LocalDate.of(2026, 12, 6), "OTHER0001");
        w.payByHand("B-302", "900.00", LocalDate.of(2026, 12, 7), "OTHER0002");
        w.api.pay(w.treasurer, StatementsApi.form(w.flats.get("B-302"), "800.00", "CHEQUE", LocalDate.of(2026, 12, 1), null, "004512", LocalDate.of(2026, 12, 1), "Sample Bank", "Somebody", null)).andExpect(status().isCreated());
        Map<Integer, JsonNode> l = w.lines(w.upload(csv("03/12/2026|UPI A-301|REF0000001|501.00", "03/12/2026|UPI A-301|REF0000002|700.00", "03/12/2026|UPI A-302|REF0000003|900.00",
                "03/12/2026|UPI B-302|REF0000004|900.00", "04/12/2026|CHQ DEP 004512||800.00", "04/12/2026|UPI A-301 004512|REF0000005|800.00", "16/12/2026|UPI A-301|REF0000006|1.00",
                "14/12/2025|UPI A-301|REF0000007|1.00", "15/12/2025|UPI A-301|REF0000008|1.00")));
        assertThat(l.values().stream().map(x -> state(x) + " " + why(x))).containsExactly("CHECK REFERENCE_OTHER_AMOUNT", "CHECK REFERENCE_OTHER_DATE", "CHECK SAME_FLAT_AMOUNT_NEAR", "MATCHED null",
                "ALREADY_RECORDED CHEQUE_NUMBER", "CHECK CHEQUE_NUMBER", "DATE_NOT_ALLOWED null", "DATE_NOT_ALLOWED null", "MATCHED null");
    }

    /** 13.2: one payment stands for one line, so two lines with one reference ask, also when the second comes with a later file. */
    @Test
    void aSecondLineWithTheSameReferenceMakesBothAsk() throws Exception {
        Map<Integer, JsonNode> l = w.lines(w.upload(csv("03/12/2026|UPI A-301|REF0000001|500.00", "03/12/2026|UPI A-302|REF0000001|600.00", "04/12/2026|UPI B-302|REF0000002|600.00")));
        assertThat(l.values().stream().map(x -> state(x) + " " + why(x))).containsExactly("CHECK REFERENCE_ON_OTHER_LINE", "CHECK REFERENCE_ON_OTHER_LINE", "MATCHED null");
        JsonNode known = l.get(2).get("known");
        assertThat(known.get("otherLine").get("rowNumber").asInt()).isEqualTo(3);
        assertThat(known.get("otherLine").get("lineId")).isEqualTo(l.get(3).get("id"));
        assertThat(known.get("otherLine").get("date").asString()).isEqualTo("2026-12-03");
        assertThat(known.toString()).doesNotContain("UPI");
        assertThat(l.get(2).get("suggestions").get(0).get("flat").get("label").asString()).isEqualTo("A-301");

        String first = w.upload(csv("05/12/2026|UPI A-301|REF0000003|500.00"));
        assertThat(state(w.only(first))).isEqualTo("MATCHED");
        String later = w.upload(csv("06/12/2026|UPI A-301|REF0000003|500.00"));
        assertThat(why(w.only(first))).as("without opening the first statement").isEqualTo("REFERENCE_ON_OTHER_LINE");
        assertThat(w.only(first).get("known").get("otherLine").get("statementId").asString()).isEqualTo(later);
        assertThat(why(w.only(later))).isEqualTo("REFERENCE_ON_OTHER_LINE");
        // in another bank account the same reference is no second line of this one
        JsonNode other = w.api.upload(w.treasurer, w.api.account(w.treasurer, "Savings"), csv("05/12/2026|UPI A-301|REF0000002|9.00"));
        assertThat(state(w.only(other.get("id").asString()))).isEqualTo("MATCHED");
    }

    /** AC-5.8. */
    @Test
    void openLinesFollowTheDataOfTheSociety() throws Exception {
        String id = w.upload(csv("03/12/2026|UPI " + w.billNumber("A-301") + "|REF0000001|500.00", "03/12/2026|UPI NINA ROY|REF0000002|600.00", "03/12/2026|UPI C-9|REF0000003|700.00"));
        assertThat(w.lines(id).values().stream().map(StatementMatchIT::state)).containsExactly("MATCHED", "NO_MATCH", "NO_MATCH");
        List<Long> versions = w.owner.queryForList("select version from statement_line where society_id = ? order by row_no", Long.class, w.society());
        w.match(id);
        assertThat(w.owner.queryForList("select version from statement_line where society_id = ? order by row_no", Long.class, w.society())).as("nothing changed, nothing saved").isEqualTo(versions);

        String bill = w.owner.queryForObject("select id::text from bill where flat_id = ?::uuid", String.class, w.flats.get("A-301"));
        long version = body(w.api.get(w.admin, "/api/v1/bills/" + bill)).get("version").asLong();
        w.api.post(w.admin, "/api/v1/bills/" + bill + "/cancel", "{\"reason\":\"Wrong amount\",\"version\":" + version + "}").andExpect(status().isOk());
        w.own(w.flats.get("B-302"), "Nina Roy", "2026-12-01");
        String c = w.api.flat(w.admin, w.api.wing(w.admin, "C"), "9");
        w.match(id);
        Map<Integer, JsonNode> l = w.lines(id);
        assertThat(l.values().stream().map(StatementMatchIT::state)).containsExactly("NO_MATCH", "CHECK", "MATCHED");
        assertThat(l.get(3).get("suggestions").get(0).get("flat").get("label").asString()).isEqualTo("B-302");
        assertThat(l.get(4).get("flat").get("id").asString()).isEqualTo(c);
        assertThat(l.get(4).get("needs").toString()).as("a flat without an owner needs a name").isEqualTo("[\"RECEIVED_FROM\"]");
        assertThat(l.get(4).get("ticked").asBoolean()).isFalse();
    }

    @Test
    void theListIsNewestFirstWithTheGaps() throws Exception {
        String savings = w.api.account(w.treasurer, "Savings");
        String first = w.upload(csv("01/12/2026|A-301|REF0000001|1.00", "03/12/2026|A-301|REF0000002|1.00"));
        String second = w.upload(csv("07/12/2026|A-301|REF0000003|1.00"));
        String other = w.api.upload(w.treasurer, savings, csv("12/12/2026|A-301|REF0000004|1.00")).get("id").asString();
        JsonNode all = body(w.api.get(w.treasurer, API).andExpect(status().isOk()));
        assertThat(all.get("items").valueStream().map(s -> s.get("id").asString())).containsExactly(other, second, first);
        assertThat(all.get("gaps").toString()).isEqualTo("[{\"bankAccountId\":\"" + w.account + "\",\"from\":\"2026-12-04\",\"to\":\"2026-12-06\"}]");
        assertThat(all.get("size").asInt()).isEqualTo(20);
        assertThat(all.get("items").get(2).get("counts").get("open").asInt()).isEqualTo(2);
        JsonNode one = body(w.api.get(w.treasurer, API + "?size=1&page=1&bankAccountId=" + w.account).andExpect(status().isOk()));
        assertThat(one.get("totalItems").asInt()).isEqualTo(2);
        assertThat(one.get("items").get(0).get("id").asString()).isEqualTo(first);
        assertThat(one.get("gaps")).hasSize(1);
        w.api.get(w.treasurer, API + "?bankAccountId=" + savings).andExpect(jsonPath("$.gaps").isEmpty());
    }

    @Test
    void anotherSocietySeesNothing() throws Exception {
        String id = w.upload(csv("03/12/2026|UPI A-301|REF0000001|500.00"));
        LoggedIn stranger = login.active(Set.of(Role.TREASURER));
        StatementTestData.Seeded seeded = StatementTestData.seed(w.owner, stranger);
        for (String path : List.of("", "/lines?tab=CHECK")) {
            w.api.get(stranger, API + "/" + id + path).andExpect(status().isNotFound());
            w.api.get(w.treasurer, API + "/" + UUID.randomUUID() + path).andExpect(status().isNotFound());
        }
        w.api.post(stranger, API + "/" + id + "/match", "").andExpect(status().isNotFound());
        w.api.get(stranger, API + "?bankAccountId=" + w.account).andExpect(jsonPath("$.items").isEmpty()).andExpect(jsonPath("$.gaps").isEmpty());
        // AC-7.7: where a payment came from, for its own society only
        String origin = StatementsApi.LINES + "/by-payment/";
        w.api.get(stranger, origin + seeded.money().payment()).andExpect(status().isOk()).andExpect(jsonPath("$.lineId").value(seeded.line().toString())).andExpect(jsonPath("$.bankAccountName").value("Current account"))
                .andExpect(jsonPath("$.last4").value("4321")).andExpect(jsonPath("$.bankText").doesNotExist());
        w.api.get(w.treasurer, origin + seeded.money().payment()).andExpect(status().isNotFound());
        w.api.get(w.treasurer, origin + w.payByHand("A-301", "5.00", StatementWorld.TODAY, "TYPED00001")).andExpect(status().isNotFound());
    }

    /** Two people open the same statement while the society has changed: both get the answer, and no line is lost. */
    @Test
    void twoPeopleOpenTheStatementAtOnce() throws Exception {
        String id = w.upload(w.sample());
        try (ExecutorService pool = Executors.newFixedThreadPool(3)) {
            for (int round = 0; round < 8; round++) {
                w.payByHand("A-302", "3500.00", LocalDate.of(2026, 12, 3), "ROUND0000" + round);
                Callable<Integer> open = () -> w.api.post(w.treasurer, API + "/" + id + "/match", "").andReturn().getResponse().getStatus();
                for (var f : pool.invokeAll(List.of(open, open))) {
                    assertThat(f.get()).as("round %d", round).isEqualTo(200);
                }
                w.reverse(w.owner.queryForObject("select id::text from payment where society_id = ? and reference = ?", String.class, w.society(), "ROUND0000" + round), "ENTERED_BY_MISTAKE");
            }
        }
        w.match(id);
        assertThat(w.lines(id)).hasSize(13);
    }
}
