package com.hsp.statement;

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
import com.hsp.statement.service.StatementCleanupJob;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;

/** F-012.1 T-11: who paid for which flat (US-8; E24, E25), and what a reversed receipt does to a line and to that memory (US-9, AC-8.6, A-4). */
class RememberedPayerIT extends AbstractIntegrationTest {

    private static final String PAYERS = "/api/v1/remembered-payers";

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired MutableClock clock;
    @Autowired StatementCleanupJob job;
    StatementWorld w;
    private int reference = 0;

    @BeforeEach
    void society() throws Exception {
        w = new StatementWorld(mvc, login, clock);
    }

    @AfterEach
    void today() {
        w.booksAreRight();
        clock.reset();
    }

    /** A line of this payer on this day, with a new reference and an amount of its own. */
    private String upload(String day, String payer) throws Exception {
        reference++;
        return w.upload(csv(day + "|UPI/CR/63370000000" + reference + "/" + payer + "/PAY|63370000000" + reference + "|" + (100 + reference) + ".00"));
    }

    private JsonNode choose(JsonNode line, String... labelAndAmount) throws Exception {
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < labelAndAmount.length; i += 2) {
            parts.add("{\"flatId\":\"" + w.flats.get(labelAndAmount[i]) + "\",\"amount\":\"" + labelAndAmount[i + 1] + "\"}");
        }
        return body(w.api.put(w.treasurer, LINES + "/" + line.get("id").asString() + "/flats", "{\"version\":" + line.get("version") + ",\"parts\":[" + String.join(",", parts) + "]}").andExpect(status().isOk()));
    }

    private void recordFor(String statement, String label) throws Exception {
        choose(w.only(statement), label, w.only(statement).get("amount").asString());
        assertThat(w.record(statement).get("recordedLines").asInt()).isEqualTo(1);
    }

    private String seen(String statement) throws Exception {
        w.match(statement);
        JsonNode l = w.only(statement);
        JsonNode signs = l.get("state").asString().equals("MATCHED") ? l.get("reasons") : l.get("suggestions").isEmpty() ? null : l.get("suggestions").get(0).get("reasons");
        return l.get("state").asString() + (signs == null || signs.isEmpty() ? "" : " " + signs.get(0).get("sign").asString());
    }

    private JsonNode payers(String query) throws Exception {
        return body(w.api.get(w.treasurer, PAYERS + query).andExpect(status().isOk())).get("items");
    }

    private String paymentOf(String statement) throws Exception {
        return w.only(statement).get("parts").valueStream().filter(p -> p.get("status").asString().equals("RECORDED")).findFirst().orElseThrow().get("paymentId").asString();
    }

    /** AC-8.1 to AC-8.3, the January line of the worked example. */
    @Test
    void aPayerIsKnownTheNextTime() throws Exception {
        String first = upload("03/12/2026", "KIRAN M/ABCD/Kiran@Bank");
        assertThat(seen(first)).isEqualTo("NO_MATCH");
        recordFor(first, "A-302");
        String next = upload("05/12/2026", "KIRAN M/ABCD/kiran@bank");
        assertThat(seen(next)).isEqualTo("MATCHED REMEMBERED_UPI");
        assertThat(w.only(next).get("flat").get("label").asString()).isEqualTo("A-302");
        assertThat(w.only(next).get("ticked").asBoolean()).isTrue();
        JsonNode p = payers("").get(0);
        assertThat(p.get("kind").asString()).isEqualTo("UPI_ID");
        assertThat(p.get("sure").asBoolean()).isTrue();
        assertThat(p.get("lastUsedOn").asString()).isEqualTo("2026-12-03");
        assertThat(p.get("flat").get("label").asString()).isEqualTo("A-302");
        assertThat(payers("")).as("the UPI ID, and then not the name").hasSize(1);

        recordFor(next, "B-302"); // the same payer for another flat
        assertThat(payers("").valueStream().map(x -> x.get("sure").asBoolean())).containsExactly(false, false);
        String third = upload("06/12/2026", "KIRAN M/ABCD/kiran@bank");
        assertThat(seen(third)).isEqualTo("CHECK REMEMBERED_SEVERAL");
        assertThat(w.only(third).get("suggestions")).hasSize(2);
    }

    @Test
    void aSplitIsNeverSure() throws Exception {
        String st = upload("03/12/2026", "MEENA J/ABCD/meena@bank");
        choose(w.only(st), "A-301", "50.00", "A-302", "51.00");
        w.record(st);
        assertThat(seen(upload("04/12/2026", "MEENA J/ABCD/meena@bank"))).isEqualTo("CHECK REMEMBERED_SEVERAL");
    }

    /** C-7: a name is only a hint. */
    @Test
    void aNameIsOnlyAHint() throws Exception {
        String st = w.upload(csv("03/12/2026|IMPS/634100000007/KIRAN MADEUP/ABCD/PAYMENT|634100000007|44.00"));
        recordFor(st, "A-302");
        JsonNode p = payers("").get(0);
        assertThat(p.get("kind").asString()).isEqualTo("NAME");
        assertThat(p.get("sure").asBoolean()).isFalse();
        assertThat(seen(w.upload(csv("04/12/2026|IMPS/634100000008/KIRAN MADEUP/ABCD/PAYMENT|634100000008|45.00")))).isEqualTo("CHECK REMEMBERED_NAME");
    }

    /** AC-8.4, 13.6 no. 12: the day of the bank counts, not the day of recording; and recording again makes it sure again. */
    @Test
    void aChangeOfTheOwnerMakesThePayerAHint() throws Exception {
        w.own(w.flats.get("A-302"), "Nina Roy", "2026-11-20"); // somebody of the flat changed in November
        String october = upload("05/10/2026", "OLD T/ABCD/old@bank");
        recordFor(october, "A-302"); // recorded in December
        assertThat(payers("").get(0).get("lastUsedOn").asString()).isEqualTo("2026-10-05");
        assertThat(payers("").get(0).get("sure").asBoolean()).isFalse();
        String now = upload("07/12/2026", "OLD T/ABCD/old@bank");
        assertThat(seen(now)).isEqualTo("CHECK REMEMBERED_OLD");
        recordFor(now, "A-302");
        assertThat(seen(upload("08/12/2026", "OLD T/ABCD/old@bank"))).isEqualTo("MATCHED REMEMBERED_UPI");
        // an older line that is recorded later does not take "last used" back
        recordFor(upload("06/10/2026", "OLD T/ABCD/old@bank"), "A-302");
        assertThat(payers("").get(0).get("lastUsedOn").asString()).isEqualTo("2026-12-07");
    }

    /** AC-8.5. */
    @Test
    void theListIsSearchedAndAPayerIsDeleted() throws Exception {
        recordFor(upload("03/12/2026", "KIRAN M/ABCD/kiran@bank"), "A-302");
        recordFor(upload("04/12/2026", "NINA R/ABCD/nina@bank"), "B-302");
        assertThat(payers("").valueStream().map(p -> p.get("payer").asString())).containsExactly("nina@bank", "kiran@bank");
        assertThat(payers("?sort=payer,asc").get(0).get("payer").asString()).isEqualTo("kiran@bank");
        assertThat(payers("?search=NINA")).hasSize(1);
        assertThat(payers("?search=b-30")).hasSize(1);
        assertThat(payers("?search=%")).isEmpty();
        assertThat(payers("?flatId=" + w.flats.get("A-302")).get(0).get("payer").asString()).isEqualTo("kiran@bank");
        w.api.get(w.treasurer, PAYERS + "?search=" + "x".repeat(41)).andExpect(status().isBadRequest());

        JsonNode kiran = payers("?search=kiran").get(0);
        String path = PAYERS + "/" + kiran.get("id").asString() + "?version=";
        LoggedIn stranger = login.active(Set.of(Role.TREASURER));
        w.api.delete(stranger, path + "0").andExpect(status().isNotFound());
        w.api.get(stranger, PAYERS).andExpect(jsonPath("$.items").isEmpty());
        w.api.delete(w.treasurer, path + "7").andExpect(status().isConflict());
        w.api.delete(w.treasurer, path + kiran.get("version")).andExpect(status().isNoContent());
        w.api.delete(w.treasurer, path + kiran.get("version")).andExpect(status().isNotFound());
        assertThat(seen(upload("05/12/2026", "KIRAN M/ABCD/kiran@bank"))).isEqualTo("NO_MATCH");
        assertThat(w.owner.queryForObject("select count(*) from remembered_payer where society_id = ? and deleted_at is not null and payer_text is null", Long.class, w.society())).isEqualTo(1);
        assertThat(w.owner.queryForList("select detail::text from audit_log where society_id = ? and action = 'REMEMBERED_PAYER_DELETED'", String.class, w.society()))
                .containsExactly("{\"flatId\": \"" + w.flats.get("A-302") + "\"}");
    }

    /** AC-9.1, AC-8.6. */
    @Test
    void aMistakeOpensTheLineAgain() throws Exception {
        String st = upload("03/12/2026", "KIRAN M/ABCD/kiran@bank/A-301");
        assertThat(seen(st)).isEqualTo("MATCHED FLAT_LABEL");
        w.record(st);
        String receipt = w.only(st).get("parts").get(0).get("receiptNumber").asString();
        recordFor(upload("04/12/2026", "KIRAN M/ABCD/kiran@bank"), "B-302"); // also pays for B-302
        assertThat(w.openLines()).isZero();
        w.reverse(paymentOf(st), "ENTERED_BY_MISTAKE");
        for (int look = 0; look < 2; look++) { // at once, and after the matching, which would say A-301 again
            JsonNode l = w.only(st);
            assertThat(l.get("state").asString()).isEqualTo("CHECK");
            assertThat(l.get("known").get("why").asString()).isEqualTo("RECEIPT_REVERSED");
            assertThat(l.get("known").get("receiptNumber").asString()).isEqualTo(receipt);
            assertThat(l.get("openAmount").asString()).isEqualTo("101.00");
            assertThat(l.get("ticked").asBoolean()).isFalse();
            assertThat(w.openLines()).isEqualTo(1);
            w.match(st);
        }
        assertThat(w.only(st).get("suggestions").get(0).get("flat").get("label").asString()).isEqualTo("A-301");
        assertThat(payers("").valueStream().map(p -> p.get("flat").get("label").asString())).as("forgotten for that flat only").containsExactly("B-302");
        recordFor(st, "A-302");
        assertThat(w.only(st).get("state").asString()).isEqualTo("RECORDED");
        assertThat(w.owner.queryForList("select flat_label || ' ' || status from payment where society_id = ? and amount = 101 order by number_in_year", String.class, w.society()))
                .containsExactly("A-301 REVERSED", "A-302 RECORDED");
        assertThat(w.owner.queryForObject("select count(distinct request_key) from payment where society_id = ? and amount = 101", Long.class, w.society())).isEqualTo(2);
    }

    /** AC-9.2. */
    /** AC-8.6 after AC-11.3 (design 14.6, A-9): nobody can say any more which payer it was, so the flat starts again. */
    @Test
    void withoutTheTextsEveryPayerOfTheFlatIsForgotten() throws Exception {
        String old = upload("03/12/2026", "KIRAN M/ABCD/kiran@bank");
        recordFor(old, "A-302");
        recordFor(upload("04/12/2026", "MEENA J/ABCD/meena@bank"), "A-302");
        recordFor(upload("05/12/2026", "ANIL S/ABCD/anil@bank"), "B-302");
        w.owner.update("update bank_statement set uploaded_at = now() - interval '12 months 1 day' where id = ?::uuid", old);
        assertThat(job.run()).isGreaterThanOrEqualTo(1);
        assertThat(w.only(old).get("textsRemoved").asBoolean()).isTrue();
        assertThat(seen(upload("06/12/2026", "KIRAN M/ABCD/kiran@bank"))).as("before the reversal").isEqualTo("MATCHED REMEMBERED_UPI");

        w.reverse(paymentOf(old), "ENTERED_BY_MISTAKE");
        assertThat(payers("").valueStream().map(p -> p.get("payer").asString() + " " + p.get("flat").get("label").asString())).containsExactly("anil@bank B-302");
        assertThat(seen(upload("07/12/2026", "KIRAN M/ABCD/kiran@bank"))).isEqualTo("NO_MATCH");
        List<String> rows = w.owner.queryForList("select target_type || ' ' || detail::text from audit_log where society_id = ? and action = 'REMEMBERED_PAYER_DELETED'", String.class, w.society());
        assertThat(rows).singleElement().satisfies(r -> assertThat(r).startsWith("flat ").contains("\"count\": 2").contains(w.flats.get("A-302")).doesNotContain("kiran").doesNotContain("meena"));
    }

    @Test
    void aFailedPaymentStaysDone() throws Exception {
        String st = upload("03/12/2026", "KIRAN M/ABCD/kiran@bank/A-301");
        w.record(st);
        w.reverse(paymentOf(st), "PAYMENT_FAILED");
        w.match(st);
        JsonNode l = w.only(st);
        assertThat(l.get("state").asString()).isEqualTo("RECORDED");
        assertThat(l.get("parts").get(0).get("status").asString()).isEqualTo("REVERSED_FAILED");
        assertThat(w.summary(st).get("payments").asInt()).isZero();
        assertThat(w.openLines()).isZero();
        assertThat(payers("")).hasSize(1);
    }

    /** AC-9.3. */
    @Test
    void onePartOfASplitIsOpenAgain() throws Exception {
        String st = w.upload(csv("03/12/2026|NEFT SOMEBODY|REF0000001|600.00"));
        choose(w.only(st), "A-301", "100.00", "A-302", "200.00", "B-302", "300.00");
        w.record(st);
        String second = w.only(st).get("parts").get(1).get("paymentId").asString();
        w.reverse(second, "ENTERED_BY_MISTAKE");
        w.match(st);
        JsonNode l = w.only(st);
        assertThat(l.get("state").asString()).isEqualTo("CHECK");
        assertThat(l.get("openAmount").asString()).isEqualTo("200.00");
        w.api.put(w.treasurer, LINES + "/" + l.get("id").asString() + "/flats", "{\"version\":" + l.get("version") + ",\"parts\":[{\"flatId\":\"" + w.flats.get("A-301") + "\",\"amount\":\"600.00\"}]}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("LINE_PARTS_SUM")).andExpect(jsonPath("$.open").value("200.00"));
        choose(l, "B-302", "200.00");
        JsonNode run = w.record(st);
        assertThat(run.get("recordedPayments").asInt()).as("of this run").isEqualTo(1);
        assertThat(run.get("recordedTotal").asString()).isEqualTo("200.00");
        assertThat(w.owner.queryForList("select flat_label || ' ' || amount || ' ' || status from payment where society_id = ? order by number_in_year", String.class, w.society()))
                .containsExactly("A-301 100.00 RECORDED", "A-302 200.00 REVERSED", "B-302 300.00 RECORDED", "B-302 200.00 RECORDED");
        // a statement with recorded money stays
        JsonNode s = body(w.api.get(w.treasurer, StatementsApi.API + "/" + st));
        w.api.delete(w.treasurer, StatementsApi.API + "/" + st + "?version=" + s.get("version")).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STATEMENT_HAS_RECORDED_LINES"));
    }

    /** A-4: a receipt typed by hand hid the line; whatever kind of reversal, the line asks at once, without anybody opening the statement. */
    @Test
    void aReversedReceiptTypedByHandOpensWhatItHid() throws Exception {
        for (String kind : List.of("ENTERED_BY_MISTAKE", "PAYMENT_FAILED")) {
            String st = upload("03/12/2026", "SOMEBODY/A-301");
            String line = w.only(st).get("reference").asString();
            String amount = w.only(st).get("amount").asString();
            String payment = w.payByHand("A-301", amount, java.time.LocalDate.of(2026, 12, 3), line);
            w.match(st);
            assertThat(w.only(st).get("state").asString()).isEqualTo("ALREADY_RECORDED");
            assertThat(w.openLines()).isZero();
            w.reverse(payment, kind);
            assertThat(w.openLines()).as(kind).isEqualTo(1);
            JsonNode l = w.only(st);
            assertThat(l.get("state").asString()).isEqualTo("CHECK");
            assertThat(l.get("known").get("why").asString()).isEqualTo("RECEIPT_REVERSED");
            w.match(st);
            recordFor(st, "A-301");
        }
        // two payments with one reference together were the line; the second one is not the one the line shows
        String st = w.upload(csv("10/12/2026|NEFT SOMEBODY|REF0000009|500.00"));
        w.payByHand("A-301", "200.00", java.time.LocalDate.of(2026, 12, 10), "REF0000009");
        w.api.pay(w.treasurer, StatementsApi.form(w.flats.get("A-302"), "300.00", "UPI", java.time.LocalDate.of(2026, 12, 11), "REF0000009", null, null, null, "Somebody", null).replace("\"confirmDuplicateReference\":false", "\"confirmDuplicateReference\":true"))
                .andExpect(status().isCreated());
        w.match(st);
        assertThat(w.only(st).get("state").asString()).isEqualTo("ALREADY_RECORDED");
        w.reverse(w.owner.queryForObject("select id::text from payment where society_id = ? and amount = 300", String.class, w.society()), "ENTERED_BY_MISTAKE");
        assertThat(w.only(st).get("state").asString()).isEqualTo("CHECK");
        // a receipt that no line knows is reversed as before
        w.reverse(w.payByHand("A-301", "1.00", java.time.LocalDate.of(2026, 12, 1), "TYPED00001"), "PAYMENT_FAILED");
        LoggedIn other = login.active(Set.of(Role.TREASURER, Role.SOCIETY_ADMIN));
        String flat = w.api.flat(other, w.api.wing(other, "A"), "1");
        String foreign = StatementsApi.read(w.api.pay(other, StatementsApi.form(flat, "5.00", "UPI", StatementWorld.TODAY, "OTHER00001", null, null, null, "Somebody", null)).andExpect(status().isCreated()), "$.payment.id");
        w.api.post(other, "/api/v1/payments/" + foreign + "/reverse", "{\"kind\":\"PAYMENT_FAILED\",\"reason\":\"Bounced back\",\"version\":0}").andExpect(status().isOk());
    }

    /** The matching that still sees the receipt and the reversal come at the same moment: the line is never left behind a reversed receipt. */
    @Test
    void aReversalWhileTheStatementIsOpened() throws Exception {
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            for (int round = 0; round < 8; round++) {
                String st = upload("03/12/2026", "SOMEBODY/A-301");
                String payment = w.payByHand("A-301", w.only(st).get("amount").asString(), java.time.LocalDate.of(2026, 12, 3), w.only(st).get("reference").asString());
                var match = pool.submit(() -> w.match(st));
                var reverse = pool.submit(() -> {
                    w.reverse(payment, "ENTERED_BY_MISTAKE");
                    return true;
                });
                match.get();
                reverse.get();
                assertThat(w.only(st).get("state").asString()).as("round %d", round).isIn("CHECK", "MATCHED");
            }
        }
    }
}
