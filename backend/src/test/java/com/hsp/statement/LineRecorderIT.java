package com.hsp.statement;

import static com.hsp.statement.StatementWorld.stamp;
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
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;

/** F-012.1 T-10: what a record run does with each line (US-7; E20 to E23). Two people at once: {@link RecordOnceIT}. */
class LineRecorderIT extends AbstractIntegrationTest {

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
        w.booksAreRight();
        clock.reset();
    }

    private JsonNode patch(JsonNode line, String fields) throws Exception {
        return body(w.api.patch(w.treasurer, LINES + "/" + line.get("id").asString(), "{\"version\":" + line.get("version") + "," + fields + "}").andExpect(status().isOk()));
    }

    private JsonNode choose(JsonNode line, String... labelAndAmount) throws Exception {
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < labelAndAmount.length; i += 2) {
            parts.add("{\"flatId\":\"" + w.flats.get(labelAndAmount[i]) + "\",\"amount\":\"" + labelAndAmount[i + 1] + "\"}");
        }
        return body(w.api.put(w.treasurer, LINES + "/" + line.get("id").asString() + "/flats", "{\"version\":" + line.get("version") + ",\"parts\":[" + String.join(",", parts) + "]}").andExpect(status().isOk()));
    }

    private static List<String> outcomes(JsonNode run) {
        return run.get("results").valueStream().map(r -> r.get("outcome").asString() + (r.get("reason").isNull() ? "" : " " + r.get("reason").asString())).toList();
    }

    private Map<String, Object> payment(String reference) {
        return w.owner.queryForMap("select * from payment where society_id = ? and reference = ?", w.society(), reference);
    }

    /** The worked example: 3 payments of 10,500.00, and after the references were typed lines 8 and 9 are two payments in one run (13.9). */
    @Test
    void theSampleIsRecorded() throws Exception {
        String st = w.upload(w.sample());
        JsonNode seen = w.summary(st);
        assertThat(seen.get("payments").asInt()).isEqualTo(3);
        assertThat(seen.get("lines").asInt()).isEqualTo(3);
        assertThat(seen.get("flats").asInt()).isEqualTo(3);
        assertThat(seen.get("total").asString()).isEqualTo("10500.00");
        assertThat(w.payments()).as("nothing before the press").isZero();
        JsonNode run = w.record(st);
        assertThat(outcomes(run)).containsExactly("RECORDED", "RECORDED", "RECORDED");
        assertThat(run.get("recordedPayments").asInt()).isEqualTo(3);
        assertThat(run.get("recordedTotal").asString()).isEqualTo("10500.00");
        assertThat(w.payments()).isEqualTo(3);
        assertThat(payment("633700000001")).containsEntry("received_from", "Leela Menon").containsEntry("mode", "UPI").containsEntry("received_on", java.sql.Date.valueOf("2026-12-03"));
        assertThat(payment("ABCDN52026120900002")).containsEntry("mode", "BANK_TRANSFER").containsEntry("received_from", "Vijay Kulkarni");
        assertThat(w.owner.queryForList("select lines || ' ' || payments || ' ' || total || ' ' || (finished_at is not null) from statement_record_run where society_id = ?", String.class, w.society()))
                .containsExactly("3 3 10500.00 true");

        w.start(w.treasurer, st, UUID.randomUUID().toString(), stamp(seen)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NOTHING_TO_RECORD"));
        Map<Integer, JsonNode> l = w.lines(st);
        patch(l.get(17), "\"reference\":\"634300000008\"");
        patch(l.get(18), "\"reference\":\"634300000009\"");
        assertThat(outcomes(w.record(st))).as("the payment of the first is no reason to ask about the second").containsExactly("RECORDED", "RECORDED");
        assertThat(w.owner.queryForList("select reference from payment where society_id = ? and amount = 1000 and flat_id = ?::uuid order by reference", String.class, w.society(), w.flats.get("A-301")))
                .containsExactly("634300000008", "634300000009");
        JsonNode s = body(w.api.get(w.treasurer, API + "/" + st));
        assertThat(s.get("counts").get("recorded").asInt()).isEqualTo(5);
        assertThat(s.get("ready").get("payments").asInt()).isZero();
    }

    /** AC-7.3: everything F-005 does for a payment, and nothing else. */
    @Test
    void aPaymentOfALineIsLikeOneTypedByHand() throws Exception {
        // typed for B-302 first, then the same through a statement for A-302: both owe 3,500.00
        w.api.pay(w.treasurer, StatementsApi.form(w.flats.get("B-302"), "1200.00", "UPI", LocalDate.of(2026, 12, 3), "HAND000001", null, null, null, "Somebody", null)).andExpect(status().isCreated());
        w.record(w.upload(csv("03/12/2026|UPI A-302|LINE000001|1200.00")));
        String same = "mode || received_on || receipt_date || financial_year || status || (cheque_number is null) || (remark is null) || society_name || recorded_by_name || recorded_by_member_id";
        assertThat(w.owner.queryForObject("select count(distinct " + same + ") from payment where society_id = ?", Long.class, w.society())).isEqualTo(1);
        assertThat(w.owner.queryForList("select number_in_year from payment where society_id = ? order by number_in_year", Integer.class, w.society())).containsExactly(1, 2);
        assertThat(w.owner.queryForList("select outstanding from flat_due where society_id = ? and flat_id in (?::uuid, ?::uuid)", BigDecimal.class, w.society(), w.flats.get("A-302"), w.flats.get("B-302")))
                .hasSize(2).allMatch(b -> b.compareTo(new BigDecimal("2300.00")) == 0);
        assertThat(w.owner.queryForObject("select count(*) from audit_log where society_id = ? and action = 'PAYMENT_RECORDED'", Long.class, w.society())).isEqualTo(2);
        assertThat(w.owner.queryForObject("select count(distinct (detail - 'receiptNumber' - 'flatLabel')) from audit_log where society_id = ? and action = 'PAYMENT_RECORDED'", Long.class, w.society())).isEqualTo(1);
        assertThat(w.owner.queryForObject("select count(*) from notification_request where society_id = ? and type like '%PAYMENT%'", Long.class, w.society())).isEqualTo(2);
    }

    /** AC-6.3: each part its own receipt, for the owner of its own flat. */
    @Test
    void aSplitGivesAReceiptToEachFlat() throws Exception {
        String st = w.upload(csv("03/12/2026|NEFT KULKARNI FAMILY|REF0000001|7000.00"));
        choose(w.only(st), "A-301", "4000.00", "B-302", "3000.00");
        JsonNode run = w.record(st);
        assertThat(outcomes(run)).containsExactly("RECORDED");
        assertThat(run.get("results").get(0).get("receiptNumbers")).hasSize(2);
        assertThat(run.get("recordedPayments").asInt()).isEqualTo(2);
        assertThat(w.owner.queryForList("select flat_label || ' ' || amount || ' ' || received_from from payment where society_id = ? order by flat_label", String.class, w.society()))
                .containsExactly("A-301 4000.00 Vijay Kulkarni", "B-302 3000.00 Raju Patil");
        assertThat(w.only(st).get("parts").valueStream().map(p -> p.get("receiptNumber").asString())).hasSize(2).doesNotContain("");
    }

    /** One refused payment of a split takes the others back with it. */
    @Test
    void aSplitIsRecordedAsAWholeOrNotAtAll() throws Exception {
        String st = w.upload(csv("03/12/2026|NEFT KULKARNI FAMILY|REF0000001|7000.00", "04/12/2026|UPI A-302|REF0000002|10.00"));
        choose(w.lines(st).get(2), "A-301", "4000.00", "B-302", "3000.00");
        String run = w.run(w.treasurer, st);
        w.owner.update("create or replace function test_refuse() returns trigger language plpgsql as 'begin raise exception ''the disk is full''; end'");
        w.owner.update("create trigger test_refuse before insert on payment for each row when (new.society_id = '" + w.society() + "' and new.flat_id = '" + w.flats.get("B-302") + "') execute function test_refuse()");
        JsonNode stopped;
        try {
            stopped = body(w.next(w.treasurer, run).andExpect(status().isOk()));
        } finally {
            w.owner.update("drop trigger test_refuse on payment");
        }
        assertThat(outcomes(stopped)).containsExactly("FAILED SERVER_FAULT");
        assertThat(stopped.get("stopped").asString()).isEqualTo("LINE_FAULT");
        assertThat(w.payments()).as("the first part went back").isZero();
        assertThat(w.owner.queryForObject("select count(*) from flat_due where society_id = ? and outstanding <> 3500", Long.class, w.society())).isZero();
        assertThat(outcomes(body(w.next(w.treasurer, run).andExpect(status().isOk())))).as("\"Continue\" takes the next line").containsExactly("RECORDED");
        assertThat(w.payments()).isEqualTo(1);
        assertThat(outcomes(w.record(st))).as("the next run tries the line again").containsExactly("RECORDED");
        assertThat(w.payments()).isEqualTo(3);
    }

    /** AC-7.8: the fault comes at the very end, in the commit. */
    @Test
    void aFaultInTheCommitLeavesNothing() throws Exception {
        String st = w.upload(csv("03/12/2026|UPI A-301|REF0000001|100.00", "04/12/2026|UPI A-302|REF0000002|200.00"));
        String run = w.run(w.treasurer, st);
        w.owner.update("create or replace function test_refuse() returns trigger language plpgsql as 'begin raise exception ''the power went out''; end'");
        w.owner.update("create constraint trigger test_refuse after update on statement_line deferrable initially deferred for each row when (new.state = 'RECORDED' and new.society_id = '" + w.society()
                + "' and new.amount = 200) execute function test_refuse()");
        JsonNode stopped;
        try {
            stopped = body(w.next(w.treasurer, run).andExpect(status().isOk()));
        } finally {
            w.owner.update("drop trigger test_refuse on statement_line");
        }
        assertThat(outcomes(stopped)).containsExactly("RECORDED", "FAILED SERVER_FAULT");
        assertThat(w.payments()).as("the line before the fault stays").isEqualTo(1);
        w.booksAreRight();
        JsonNode read = body(w.api.get(w.treasurer, StatementsApi.RUNS + "/" + run).andExpect(status().isOk()));
        assertThat(read.get("recordedLines").asInt()).isEqualTo(1);
        assertThat(read.get("failedLines").asInt()).isEqualTo(1);
        assertThat(w.lines(st).get(3).get("lastFailure").asString()).isEqualTo("SERVER_FAULT");
        String again = w.run(w.treasurer, st);
        assertThat(outcomes(body(w.next(w.treasurer, again)))).containsExactly("RECORDED");
        // and after the commit: the answer is lost, the same step is asked for again
        assertThat(outcomes(body(w.next(w.treasurer, again)))).isEmpty();
        assertThat(w.payments()).isEqualTo(2);
    }

    /** AC-7.4, AC-4.7: what changed between the press and the line; the others go on. */
    @Test
    void whatChangedMeanwhileIsNotRecorded() throws Exception {
        String wing = w.api.wing(w.admin, "Z");
        w.flats.put("Z-1", w.api.flat(w.admin, wing, "1"));
        String st = w.upload(csv("03/12/2026|NEFT FLAT GONE|REF0000001|100.00", "03/12/2026|UPI A-301|REF0000002|200.00", "03/12/2026|UPI A-302|REF0000003|300.00", "03/12/2026|NEFT CHOSEN|REF0000004|400.00",
                "03/12/2026|UPI B-302|REF0000005|500.00", "03/12/2026|UPI B-302 004512|REF0000006|600.00", "03/12/2026|UPI A-301|REF0000007|700.00", "15/12/2025|UPI A-301|REF0000008|800.00",
                "03/12/2026|UPI " + w.billNumber("A-302") + "|REF0000009|900.00"));
        Map<Integer, JsonNode> l = w.lines(st);
        choose(patch(l.get(2), "\"receivedFrom\":\"Mina Shah\""), "Z-1", "100.00");
        choose(l.get(5), "A-302", "400.00");
        String run = w.run(w.treasurer, st);
        // all of this happens after the press
        w.api.delete(w.admin, "/api/v1/flats/" + w.flats.get("Z-1") + "?version=" + w.api.flatVersion(w.admin, w.flats.get("Z-1"))).andExpect(status().is2xxSuccessful());
        String bill = w.owner.queryForObject("select id::text from bill where flat_id = ?::uuid", String.class, w.flats.get("A-302"));
        w.api.post(w.admin, "/api/v1/bills/" + bill + "/cancel", "{\"reason\":\"Wrong amount\",\"version\":" + body(w.api.get(w.admin, "/api/v1/bills/" + bill)).get("version") + "}").andExpect(status().isOk());
        w.payByHand("A-301", "200.00", LocalDate.of(2026, 12, 3), "REF0000002");
        w.payByHand("A-302", "301.00", LocalDate.of(2026, 12, 3), "REF0000003");
        w.payByHand("A-302", "400.00", LocalDate.of(2026, 12, 4), "TYPED00004");
        w.api.pay(w.treasurer, StatementsApi.form(w.flats.get("B-302"), "600.00", "CHEQUE", LocalDate.of(2026, 10, 1), null, "004512", LocalDate.of(2026, 10, 1), "Sample Bank", "Somebody", null)).andExpect(status().isCreated());
        patch(w.lines(st).get(8), "\"hold\":true");

        JsonNode done = body(w.next(w.treasurer, run).andExpect(status().isOk()));
        // the oldest first: 15-Dec-2025, then the rows of 3-Dec-2026 without the one that was put on hold
        assertThat(outcomes(done)).containsExactly("RECORDED", "FAILED FLAT_GONE", "FAILED ALREADY_RECORDED", "FAILED REFERENCE_USED", "FAILED MAYBE_RECORDED", "RECORDED", "FAILED MAYBE_RECORDED",
                "FAILED CHANGED_MEANWHILE");
        assertThat(done.get("recordedLines").asInt()).isEqualTo(2);
        assertThat(done.get("failedLines").asInt()).as("each with its reason").isEqualTo(6);
        assertThat(done.get("changedLines").asInt()).as("the one that was put on hold").isEqualTo(1);
        assertThat(done.get("otherLines").asInt()).isZero();
        assertThat(done.get("finished").asBoolean()).isTrue();
        Map<Integer, JsonNode> after = w.lines(st);
        assertThat(after.values().stream().map(x -> x.get("state").asString() + " " + (x.get("lastFailure").isNull() ? "" : x.get("lastFailure").asString()))).containsExactly("NO_MATCH FLAT_GONE",
                "ALREADY_RECORDED ALREADY_RECORDED", "CHECK REFERENCE_USED", "CHECK MAYBE_RECORDED", "RECORDED ", "CHECK MAYBE_RECORDED", "MATCHED ", "RECORDED ", "NO_MATCH CHANGED_MEANWHILE");
        assertThat(w.payments()).isEqualTo(2);
    }

    /** 13.9: the choice answers the question of the twins, and only what was typed since asks again. */
    @Test
    void twoChosenLinesWithOneReferenceAreTwoPayments() throws Exception {
        String st = w.upload(csv("03/12/2026|NEFT RTGS|REF0000001|500.00", "03/12/2026|NEFT RTGS 2|REF0000001|500.00"));
        assertThat(w.lines(st).values()).allMatch(l -> l.get("state").asString().equals("CHECK"));
        choose(w.lines(st).get(2), "A-301", "500.00");
        choose(w.lines(st).get(3), "A-301", "500.00");
        assertThat(outcomes(w.record(st))).containsExactly("RECORDED", "RECORDED");
        assertThat(w.payments()).isEqualTo(2);

        // the same from two uploads: the payment of the first was recorded after the choice, so the second asks
        String one = w.upload(csv("05/12/2026|NEFT RTGS|REF0000002|600.00"));
        String two = w.upload(csv("06/12/2026|NEFT RTGS|REF0000002|600.00"));
        choose(w.only(one), "A-301", "600.00");
        choose(w.only(two), "A-301", "600.00");
        assertThat(outcomes(w.record(one))).containsExactly("RECORDED");
        w.match(two);
        assertThat(w.only(two).get("state").asString()).isEqualTo("CHECK");
        assertThat(w.only(two).get("known").get("receiptNumber").asString()).isNotBlank();
        assertThat(w.summary(two).get("payments").asInt()).isZero();
        // a person who saw that chooses once more: then it is recorded
        choose(w.only(two), "A-302", "600.00");
        assertThat(outcomes(w.record(two))).containsExactly("RECORDED");
    }

    /** AC-7.2. */
    @Test
    void onlyWhatWasConfirmedIsStarted() throws Exception {
        String st = w.upload(csv("03/12/2026|UPI A-301|REF0000001|100.00", "04/12/2026|UPI A-302|REF0000002|200.00"));
        JsonNode seen = w.summary(st);
        String key = UUID.randomUUID().toString();
        for (String wrong : List.of(stamp(seen).replace("\"payments\":2", "\"payments\":3"), stamp(seen).replace("300.00", "300.01"), stamp(seen).replaceAll("stamp\":\"[0-9a-f]{4}", "stamp\":\"0000"))) {
            w.start(w.treasurer, st, key, wrong).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STATEMENT_SELECTION_CHANGED")).andExpect(jsonPath("$.summary.payments").value(2))
                    .andExpect(jsonPath("$.summary.total").value("300.00"));
        }
        for (String bad : List.of("{}", stamp(seen).replaceAll("stamp\":\"[0-9a-f]{4}", "stamp\":\""))) {
            w.start(w.treasurer, st, key, bad).andExpect(status().isBadRequest());
        }
        w.start(w.treasurer, st, null, stamp(seen)).andExpect(status().isBadRequest());
        // the same sum, another flat: the figures are equal, the stamp is not
        choose(w.lines(st).get(2), "B-302", "100.00");
        w.start(w.treasurer, st, key, stamp(seen)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STATEMENT_SELECTION_CHANGED"));
        // a payment typed by hand meanwhile: the lines are matched before the start, and the new figures stay
        seen = w.summary(st);
        w.payByHand("A-302", "200.00", LocalDate.of(2026, 12, 4), "REF0000002");
        w.start(w.treasurer, st, key, stamp(seen)).andExpect(status().isConflict()).andExpect(jsonPath("$.summary.payments").value(1)).andExpect(jsonPath("$.summary.total").value("100.00"));
        assertThat(w.summary(st).get("payments").asInt()).isEqualTo(1);
        assertThat(w.owner.queryForObject("select count(*) from statement_record_run where society_id = ?", Long.class, w.society())).isZero();
        assertThat(w.payments()).isZero();
    }

    @Test
    void aRunBelongsToThePersonWhoStartedIt() throws Exception {
        String st = w.upload(csv("03/12/2026|UPI A-301|REF0000001|100.00"));
        String run = w.run(w.treasurer, st);
        LoggedIn colleague = login.active(w.admin.society(), Set.of(Role.TREASURER));
        LoggedIn stranger = login.active(Set.of(Role.TREASURER));
        for (LoggedIn who : List.of(colleague, stranger)) {
            w.next(who, run).andExpect(status().isNotFound());
            w.api.get(who, StatementsApi.RUNS + "/" + run).andExpect(status().isNotFound());
        }
        w.api.get(stranger, API + "/" + st + "/record-summary").andExpect(status().isNotFound());
        w.start(stranger, st, UUID.randomUUID().toString(), stamp(w.summary(st))).andExpect(status().isNotFound());
        // left behind: a colleague starts again and records the line; the first run is over and nothing is recorded twice
        String second = w.run(colleague, st);
        assertThat(outcomes(body(w.next(colleague, second).andExpect(status().isOk())))).containsExactly("RECORDED");
        JsonNode first = body(w.next(w.treasurer, run).andExpect(status().isOk()));
        assertThat(first.get("results")).isEmpty();
        assertThat(first.get("otherLines").asInt()).isEqualTo(1);
        assertThat(first.get("changedLines").asInt()).as("taken over is not changed").isZero();
        assertThat(first.get("finished").asBoolean()).isTrue();
        assertThat(w.payments()).isEqualTo(1);
    }

    /** AC-6.5: a cheque or cash line is not recorded here, whatever is chosen. */
    @Test
    void chequeAndCashLinesAreNeverReady() throws Exception {
        String st = w.upload(csv("03/12/2026|CHQ DEP 004512 A-301|004512|100.00", "04/12/2026|CASH DEP A-302||200.00"));
        for (JsonNode l : w.lines(st).values()) {
            choose(l, "B-302", l.get("amount").asString());
        }
        assertThat(w.summary(st).get("payments").asInt()).isZero();
        w.start(w.treasurer, st, UUID.randomUUID().toString(), stamp(w.summary(st))).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NOTHING_TO_RECORD"));
    }

    /** A step is 25 lines; the run goes on where it stopped. */
    @Test
    void aRunGoesInSteps() throws Exception {
        String st = w.upload(csv(IntStream.range(0, 30).mapToObj(i -> "03/12/2026|UPI A-301|STEP0000" + (10 + i) + "|" + (1 + i) + ".00").toArray(String[]::new)));
        String run = w.run(w.treasurer, st);
        JsonNode one = body(w.next(w.treasurer, run));
        assertThat(one.get("recordedLines").asInt()).isEqualTo(25);
        assertThat(one.get("remaining").asInt()).isEqualTo(5);
        assertThat(one.get("finished").asBoolean()).isFalse();
        JsonNode two = body(w.next(w.treasurer, run));
        assertThat(two.get("results")).hasSize(5);
        assertThat(two.get("finished").asBoolean()).isTrue();
        assertThat(two.get("recordedTotal").asString()).isEqualTo("465.00");
    }

    /** AC-11.4: what residents read of such a payment holds nothing of the bank. */
    @Test
    void residentsReadNoBankText() throws Exception {
        w.record(w.upload(csv("03/12/2026|UPI/CR/SUNITA SECRETNAME/secretname@bank/A-302|REF0000001|3500.00")));
        LoggedIn owner = login.login(w.owners.get("A-302"), "WEB");
        String mine = w.api.get(owner, "/api/v1/my-payments").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(mine).contains("3500.00").doesNotContainIgnoringCase("secretname").doesNotContain("statement").doesNotContain("bankText");
        assertThat(w.owner.queryForObject("select count(*) from notification_request where society_id = ? and lower(notification_request::text) like '%secretname%'", Long.class, w.society())).isZero();
        assertThat(w.owner.queryForObject("select count(*) from payment where society_id = ? and lower(payment::text) like '%secretname%'", Long.class, w.society())).isZero();
    }
}
