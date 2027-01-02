package com.hsp.statement;

import static com.hsp.statement.StatementsApi.LINES;
import static com.hsp.statement.StatementsApi.body;
import static com.hsp.statement.StatementsApi.csv;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.TestLogin;
import java.time.LocalDate;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;

/** F-012.1 T-25 (design 16.9, BUG-3): a bank that writes zeros or letters in front of a reference, through the server. No money is counted twice because of them. */
class StatementReferenceIT extends AbstractIntegrationTest {

    private static final LocalDate NEAR = LocalDate.of(2026, 12, 5);
    private static final LocalDate FAR = LocalDate.of(2026, 11, 20);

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

    private static String answer(JsonNode line) {
        JsonNode known = line.get("known");
        return line.get("state").asString() + (known == null || known.isNull() ? "" : " " + known.get("why").asString());
    }

    /** The steps of BUG-3: typed by hand, then read from a statement that fills its references up with zeros. */
    @Test
    void whatWasTypedByHandIsNotRecordedAgain() throws Exception {
        w.payByHand("A-302", "4500.00", NEAR, "634400000501");
        w.payByHand("A-302", "4501.00", NEAR, "634400000502");
        w.payByHand("A-302", "4502.00", FAR, "634400000503");
        w.payByHand("A-302", "4503.00", FAR, "634400000504");
        w.payByHand("B-302", "4504.00", NEAR, "UTR634400000505");
        w.payByHand("B-302", "4505.00", FAR, "UTR634400000506");
        String st = w.upload(csv("06/12/2026|NEFT CR 634400000501 SOMEBODY|0000634400000501|4500.00", "06/12/2026|NEFT CR 634400000502 SOMEBODY B-302|0000634400000502|4501.00",
                "06/12/2026|NEFT CR 634400000503 SOMEBODY|0000634400000503|4502.00", "06/12/2026|NEFT CR 634400000504 SOMEBODY A-302|0000634400000504|4503.00",
                "06/12/2026|NEFT CR 634400000505 SOMEBODY B-302|634400000505|4504.00", "06/12/2026|NEFT CR 634400000506 SOMEBODY A-302|634400000506|4505.00", "06/12/2026|NEFT CR SOMEBODY A-301|0000634400000507|4506.00"));
        Map<Integer, JsonNode> lines = w.lines(st);
        assertThat(lines.values().stream().map(StatementReferenceIT::answer)).containsExactly("ALREADY_RECORDED SAME_REFERENCE", "ALREADY_RECORDED SAME_REFERENCE", "CHECK REFERENCE_OTHER_DATE",
                "CHECK REFERENCE_OTHER_DATE", "CHECK REFERENCE_ALIKE", "CHECK REFERENCE_ALIKE", "MATCHED");
        assertThat(lines.get(2).get("reference").asString()).as("shown as the bank wrote it").isEqualTo("0000634400000501");
        assertThat(w.summary(st).get("payments").asInt()).isEqualTo(1);
        assertThat(w.record(st).get("recordedPayments").asInt()).isEqualTo(1);
        assertThat(w.owner.queryForList("select flat_label || ' ' || reference from payment where society_id = ? and received_from <> 'Somebody'", String.class, w.society()))
                .as("one press records only the new money, with the reference of the bank").containsExactly("A-301 0000634400000507");
        w.booksAreRight();
    }

    /** "For the tester" in 16.14: every reference is padded, and ten payments were typed before. */
    @Test
    void aBankThatPadsEveryReference() throws Exception {
        for (int i = 0; i < 10; i++) {
            w.payByHand("A-301", (100 + i) + ".00", FAR, "6345000006" + (10 + i));
        }
        String st = w.upload(csv(IntStream.range(0, 20).mapToObj(i -> "05/12/2026|NEFT CR SOMEBODY A-301|0000006345000006" + (10 + i) + "|" + (100 + i) + ".00").toArray(String[]::new)));
        assertThat(w.record(st).get("recordedPayments").asInt()).isEqualTo(10);
        assertThat(w.owner.queryForObject("select count(*) || ' ' || sum(amount) from payment where society_id = ?", String.class, w.society())).isEqualTo("20 2190.00");
        w.booksAreRight();
    }

    @Test
    void twoLinesWhoseReferencesDifferOnlyInZerosAreBothAsked() throws Exception {
        byte[] file = csv("05/12/2026|NEFT CR SOMEBODY A-301|634400000601|700.00", "06/12/2026|NEFT CR SOMEBODY A-301|0000634400000601|800.00");
        w.api.preview(w.treasurer, w.account, file, null).andExpect(jsonPath("$.warnings[0].code").value("REFERENCE_REPEATS")).andExpect(jsonPath("$.warnings[0].count").value(2));
        String st = w.upload(file);
        assertThat(w.lines(st).values().stream().map(StatementReferenceIT::answer)).containsExactly("CHECK REFERENCE_ON_OTHER_LINE", "CHECK REFERENCE_ON_OTHER_LINE");
        assertThat(w.summary(st).get("payments").asInt()).isZero();

        // one of them is no payment: then the other one is worked out again at once, without anybody opening the statement
        JsonNode first = w.lines(st).get(2);
        w.api.post(w.treasurer, LINES + "/" + first.get("id").asString() + "/set-aside", "{\"version\":" + first.get("version") + ",\"reason\":\"INTEREST\"}").andExpect(status().isOk());
        assertThat(w.owner.queryForObject("select state from statement_line where society_id = ? and amount = 800", String.class, w.society())).isEqualTo("MATCHED");
    }

    @Test
    void aTypedReferenceIsComparedTheSameWay() throws Exception {
        String st = w.upload(csv("05/12/2026|NEFT CR SOMEBODY A-301|634400000701|700.00", "06/12/2026|NEFT SOMEBODY A-302||800.00"));
        JsonNode second = w.lines(st).get(3);
        for (String typed : new String[] {"0000634400000701", "UTR634400000701"}) {
            w.api.patch(w.treasurer, LINES + "/" + second.get("id").asString(), "{\"version\":" + second.get("version") + ",\"reference\":\"" + typed + "\"}").andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("LINE_REFERENCE_ON_OTHER_LINE"));
        }
        JsonNode changed = body(w.api.patch(w.treasurer, LINES + "/" + second.get("id").asString(), "{\"version\":" + second.get("version") + ",\"reference\":\"0000634400000702\"}").andExpect(status().isOk()));
        assertThat(changed.get("referenceTyped").asString()).as("kept as it was typed").isEqualTo("0000634400000702");
        w.payByHand("A-302", "800.00", LocalDate.of(2026, 12, 6), "634400000702");
        w.match(st);
        assertThat(answer(w.lines(st).get(3))).isEqualTo("ALREADY_RECORDED SAME_REFERENCE");
    }

    /** US-9, A-4: the line shows the first of two payments; the other one is reversed, and its reference has no zeros. */
    @Test
    void aReversalOpensALineThatOnlyItsReferenceHid() throws Exception {
        w.payByHand("A-301", "200.00", NEAR, "634400000801");
        String second = StatementsApi.read(w.api.pay(w.treasurer, StatementsApi.form(w.flats.get("A-302"), "300.00", "UPI", LocalDate.of(2026, 12, 6), "634400000801", null, null, null, "Somebody", null)
                .replace("\"confirmDuplicateReference\":false", "\"confirmDuplicateReference\":true")).andExpect(status().isCreated()), "$.payment.id");
        String st = w.upload(csv("05/12/2026|NEFT CR SOMEBODY|0000634400000801|500.00"));
        assertThat(answer(w.only(st))).isEqualTo("ALREADY_RECORDED SAME_REFERENCE");
        w.reverse(second, "PAYMENT_FAILED");
        assertThat(w.owner.queryForObject("select state from statement_line where society_id = ?", String.class, w.society())).isEqualTo("CHECK");
        assertThat(w.openLines()).isEqualTo(1);
    }

    /** Typed between the press and the turn of the line. */
    @Test
    void anAlikePaymentInTheLastMomentStopsTheLine() throws Exception {
        String st = w.upload(csv("05/12/2026|NEFT CR SOMEBODY A-301|634400000901|700.00"));
        String run = w.run(w.treasurer, st);
        w.payByHand("B-302", "9.00", FAR, "UTR634400000901");
        JsonNode done = body(w.next(w.treasurer, run).andExpect(status().isOk()));
        assertThat(done.get("results").get(0).get("reason").asString()).isEqualTo("REFERENCE_USED");
        assertThat(answer(w.only(st))).isEqualTo("CHECK REFERENCE_ALIKE");
        assertThat(w.payments()).isZero();
    }

    /** Row 1g. A cheque number keeps its zeros: 004712. */
    @Test
    void aPaddedChequeNumberAsks() throws Exception {
        w.api.pay(w.treasurer, StatementsApi.form(w.flats.get("B-302"), "5200.00", "CHEQUE", LocalDate.of(2026, 11, 28), null, "004712", LocalDate.of(2026, 11, 27), "Sample Bank", "Somebody", null))
                .andExpect(status().isCreated());
        String st = w.upload(csv("05/12/2026|CHQ DEP MICR CLEARING B-302|0000000004712|5200.00"));
        assertThat(answer(w.only(st))).isEqualTo("CHECK CHEQUE_NUMBER");
    }
}
