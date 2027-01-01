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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;

/** The tester of F-012.1: whatever people do with a statement, the books hold exactly the money of the bank, once (US-4, US-7, US-9). Every line is made up. */
class StatementMoneyTesterIT extends AbstractIntegrationTest {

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

    private BigDecimal live(String label) {
        return w.owner.queryForObject("select coalesce(sum(amount), 0) from payment where society_id = ? and flat_id = ?::uuid and status = 'RECORDED'", BigDecimal.class, w.society(), w.flats.get(label));
    }

    private JsonNode choose(JsonNode line, String... labelAndAmount) throws Exception {
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < labelAndAmount.length; i += 2) {
            parts.add("{\"flatId\":\"" + w.flats.get(labelAndAmount[i]) + "\",\"amount\":\"" + labelAndAmount[i + 1] + "\"}");
        }
        return body(w.api.put(w.treasurer, LINES + "/" + line.get("id").asString() + "/flats", "{\"version\":" + line.get("version") + ",\"parts\":[" + String.join(",", parts) + "]}").andExpect(status().isOk()));
    }

    private static String state(JsonNode line) {
        return line.get("state").asString();
    }

    private static String why(JsonNode line) {
        return line.get("known").isNull() ? "-" : line.get("known").get("why").asString();
    }

    /** One month with everything that happens to it. The bank got 15,250.00; the books must say the same at the end, flat by flat. */
    @Test
    void aWholeMonthIsInTheBooksOnce() throws Exception {
        w.payByHand("A-301", "500.00", LocalDate.of(2026, 12, 3), "HAND000001"); // typed before the upload
        String[] first = {"02/12/2026|UPI/CR/A-301 DEC|BANK000001|3500.00", "03/12/2026|UPI/CR/A-302 DEC|BANK000002|1000.00", "03/12/2026|UPI/CR/A-302 DEC|BANK000003|1000.00",
                "04/12/2026|NEFT CR KULKARNI FAMILY|BANK000004|7000.00", "04/12/2026|UPI/CR/MAINT A-301|HAND000001|500.00", "05/12/2026|NEFT CR SOMEBODY|BANK000006|750.00",
                "06/12/2026|UPI/CR/MAINT B-302|BANK000007|900.00"};
        String one = w.upload(csv(first));
        String same = w.upload(csv(first));
        assertThat(w.lines(same)).as("the same file again").isEmpty();
        assertThat(body(w.api.get(w.treasurer, API + "/" + same)).get("alreadyKnownAtUpload").asInt()).isEqualTo(7);
        String[] second = {first[4], first[5], first[6], "09/12/2026|UPI/CR/B-302 DEC|BANK000008|600.00"};
        String two = w.upload(csv(second));
        assertThat(w.lines(two)).as("an overlapping period").hasSize(1);

        Map<Integer, JsonNode> lines = w.lines(one);
        assertThat(state(lines.get(6)) + " " + why(lines.get(6))).as("typed by hand before").isEqualTo("ALREADY_RECORDED SAME_REFERENCE");
        choose(lines.get(5), "A-301", "3000.00", "B-302", "4000.00");
        w.payByHand("A-302", "750.00", LocalDate.of(2026, 12, 6), "BANK000006"); // typed after the upload
        w.record(one);
        w.record(two);
        assertThat(state(w.lines(one).get(7)) + " " + why(w.lines(one).get(7))).as("typed by hand after").isEqualTo("ALREADY_RECORDED SAME_REFERENCE");

        // the 900.00 was for A-302: reversed as a mistake, asked again, recorded for the right flat
        JsonNode wrong = w.lines(one).get(8);
        w.reverse(wrong.get("parts").get(0).get("paymentId").asString(), "ENTERED_BY_MISTAKE");
        assertThat(w.record(w.upload(csv("10/12/2026|UPI/CR/A-301 ONE|BANK000009|0.01"))).get("recordedPayments").asInt()).isEqualTo(1);
        w.match(one);
        assertThat(state(w.lines(one).get(8)) + " " + why(w.lines(one).get(8))).isEqualTo("CHECK RECEIPT_REVERSED");
        assertThat(w.summary(one).get("payments").asInt()).as("never ticked by itself again").isZero();
        choose(w.lines(one).get(8), "A-302", "900.00");
        w.record(one);

        assertThat(live("A-301")).isEqualByComparingTo("7000.01"); // 3,500.00 + 3,000.00 + 500.00 by hand + 0.01
        assertThat(live("A-302")).isEqualByComparingTo("3650.00"); // 2 x 1,000.00 + 750.00 by hand + 900.00
        assertThat(live("B-302")).isEqualByComparingTo("4600.00"); // 4,000.00 + 600.00
        assertThat(w.openLines()).isZero();
        for (String st : List.of(one, two, same)) { // the same files and the same presses once more change nothing
            w.match(st);
            w.start(w.treasurer, st, UUID.randomUUID().toString(), stamp(w.summary(st))).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NOTHING_TO_RECORD"));
        }
        assertThat(w.lines(w.upload(csv(first)))).isEmpty();
        assertThat(live("A-301").add(live("A-302")).add(live("B-302"))).isEqualByComparingTo("15250.01");
    }

    /** Deviation 39: somebody starts, leaves after the first step, and a colleague and he go on at the same moment. */
    @Test
    void aRecordingThatWasLeftGoesOnWithTheRestOnce() throws Exception {
        String st = w.upload(csv(IntStream.range(0, 60).mapToObj(i -> "0" + (1 + i % 9) + "/12/2026|UPI/CR/A-302 PART " + i + "|LEFT" + (100000 + i) + "|" + (10 + i) + ".00").toArray(String[]::new)));
        String run = w.run(w.treasurer, st);
        assertThat(body(w.next(w.treasurer, run).andExpect(status().isOk())).get("recordedLines").asInt()).isEqualTo(25);
        JsonNode seen = w.match(st); // he comes back
        assertThat(seen.get("counts").get("recorded").asInt()).isEqualTo(25);
        assertThat(seen.get("ready").get("payments").asInt()).isEqualTo(35);

        LoggedIn colleague = login.active(w.admin.society(), Set.of(Role.TREASURER));
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            List<Future<?>> both = new ArrayList<>();
            for (LoggedIn who : List.of(w.treasurer, colleague)) {
                both.add(pool.submit(() -> {
                    var started = w.start(who, st, UUID.randomUUID().toString(), stamp(w.summary(st))).andReturn().getResponse();
                    if (started.getStatus() == 201) {
                        String id = StatementsApi.JSON.readTree(started.getContentAsString()).get("id").asString();
                        for (int i = 0; i < 20 && !body(w.next(who, id)).path("finished").asBoolean(true); i++) {
                        }
                    }
                    return null;
                }));
            }
            for (Future<?> f : both) {
                f.get();
            }
        }
        assertThat(w.payments()).isEqualTo(60);
        assertThat(live("A-302")).isEqualByComparingTo(new BigDecimal(IntStream.range(0, 60).map(i -> 10 + i).sum()));
    }

    /** The reference that a person typed on one line stands in the file of the next month on another line. */
    @Test
    void aTypedReferenceMeetsTheSameOneThatWasRead() throws Exception {
        String one = w.upload(csv("03/12/2026|BY TRANSFER A-301||800.00"));
        JsonNode line = w.only(one);
        assertThat(line.get("ticked").asBoolean()).as("a reference is needed").isFalse();
        w.api.patch(w.treasurer, LINES + "/" + line.get("id").asString(), "{\"version\":" + line.get("version") + ",\"reference\":\"meet000001\"}").andExpect(status().isOk());
        w.record(one);
        String two = w.upload(csv("04/12/2026|BY TRANSFER FOR A-302|MEET000001|800.00"));
        assertThat(state(w.only(two)) + " " + why(w.only(two))).isEqualTo("CHECK REFERENCE_ON_OTHER_LINE");
        assertThat(w.summary(two).get("payments").asInt()).isZero();
        assertThat(w.payments()).isEqualTo(1);
    }

    /** Deviation 35: the cheque is typed in the normal form with the values of its line; back on the statement it is counted once. */
    @Test
    void aChequeIsTypedFromItsLine() throws Exception {
        String st = w.upload(csv("05/12/2026|CHQ DEP 004512 A-301||3500.00", "06/12/2026|CLG A-302||3500.00"));
        assertThat(w.lines(st).values()).noneMatch(l -> l.get("ticked").asBoolean());
        w.api.pay(w.treasurer, StatementsApi.form(w.flats.get("A-301"), "3500.00", "CHEQUE", LocalDate.of(2026, 12, 5), null, "004512", LocalDate.of(2026, 12, 1), "Sample Bank", "Somebody", null)).andExpect(status().isCreated());
        w.api.pay(w.treasurer, StatementsApi.form(w.flats.get("A-302"), "3500.00", "CHEQUE", LocalDate.of(2026, 12, 6), null, "004513", LocalDate.of(2026, 12, 1), "Sample Bank", "Somebody", null)).andExpect(status().isCreated());
        w.match(st);
        Map<Integer, JsonNode> l = w.lines(st);
        assertThat(state(l.get(2)) + " " + why(l.get(2))).isEqualTo("ALREADY_RECORDED CHEQUE_NUMBER");
        assertThat(state(l.get(3)) + " " + why(l.get(3))).as("without the number in the text a person answers").isEqualTo("CHECK SAME_FLAT_AMOUNT_NEAR");
        w.api.post(w.treasurer, LINES + "/" + l.get(3).get("id").asString() + "/set-aside", "{\"version\":" + l.get(3).get("version") + ",\"reason\":\"ALREADY_RECORDED\"}").andExpect(status().isOk());
        assertThat(w.openLines()).isZero();
        assertThat(w.payments()).as("HSP recorded none of them").isZero();
    }
}
