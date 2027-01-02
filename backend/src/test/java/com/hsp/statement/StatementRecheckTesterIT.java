package com.hsp.statement;

import static com.hsp.statement.StatementsApi.csv;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.TestLogin;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;

/** The tester of F-012.1, round 2: BUG-1 to BUG-5 and O-1 to O-3 of the test report, with other texts than the developer's, from the upload to the books. Every line is made up. */
class StatementRecheckTesterIT extends AbstractIntegrationTest {

    private static final String PAYER = "UPI/CR/6348000009%02d/SUNITA/ABCD/sunita@bank/";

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

    /** @param texts bank text to the flat that a person reads in it, or null when he would ask. One press must record exactly the lines with a flat. */
    private void onePressRecordsOnlyWhatIsSure(Map<String, String> texts, String reference) throws Exception {
        List<String> rows = new ArrayList<>();
        List<String> wanted = new ArrayList<>();
        texts.forEach((text, flat) -> {
            int i = rows.size();
            rows.add("08/12/2026|" + text + "|" + reference + (1000 + i) + "|" + (200 + i) + ".00");
            if (flat != null) {
                wanted.add(flat + " " + (200 + i) + ".00");
            }
        });
        long before = w.payments();
        String st = w.upload(csv(rows.toArray(String[]::new)));
        List<String> ticked = w.lines(st).values().stream().filter(l -> l.get("ticked").asBoolean()).map(l -> l.get("bankText").asString()).toList();
        assertThat(ticked).containsExactlyInAnyOrderElementsOf(texts.entrySet().stream().filter(e -> e.getValue() != null).map(Map.Entry::getKey).toList());
        assertThat(w.record(st).get("recordedPayments").asInt()).isEqualTo(wanted.size());
        assertThat(w.payments() - before).isEqualTo(wanted.size());
        assertThat(w.owner.queryForList("select flat_label || ' ' || amount from payment where society_id = ? and reference like ? order by amount", String.class, w.society(), reference + "%")).containsExactlyElementsOf(wanted);
    }

    @Test
    void whatRoundOneFoundIsAskedNow() throws Exception {
        String bill = w.billNumber("A-301");
        String lastPart = w.billNumber("B-302").substring(8);
        String first = w.upload(csv("02/12/2026|" + PAYER.formatted(1) + "A-302|FIRST00001|90.00"));
        assertThat(w.record(first).get("recordedPayments").asInt()).as("sunita@bank pays for A-302 from now on").isEqualTo(1);

        Map<String, String> texts = new LinkedHashMap<>();
        // BUG-1: a label inside a UPI ID that is cut, wrapped or ends in a digit
        texts.put("UPI/CR/634800000101/MEENA/ABCD/b-302@b/DEC", null);
        texts.put("UPI/CR/634800000102/MEENA/ABCD/a301.meena @bank/DEC", null);
        texts.put("UPI/CR/634800000103/MEENA/ABCD/b302@bank9/DEC", null);
        texts.put("UPI/CR/634800000104/MEENA/ABCD/meena@bank/B-302 DEC", "B-302");
        // BUG-2: money for two flats
        texts.put("A-301 + FLAT NO 302", null);
        texts.put("MAINT A-301 WITH 302", null);
        texts.put("BILL " + bill + " PLUS " + lastPart, null);
        texts.put("BILL " + bill + " DEC", "A-301");
        // BUG-4: the first word says what the line is
        texts.put("UPI/CR/634800000105/MEENA/ABCD/meena@bank/CLEARING DUES B-302", "B-302");
        // BUG-5: the letters of "A / C" and "N/A" are no wing
        texts.put("PAID FROM A / C 302", null);
        texts.put("N/A 302 DEC", null);
        // O-2: money of the society that came back
        texts.put("IMPS RETURN B-302 ACCOUNT CLOSED", null);
        texts.put("REV UPI A-302 DEPOSIT", null);
        // O-3: a remembered payer names another flat
        texts.put(PAYER.formatted(2) + "MAINT B 302", null);
        texts.put(PAYER.formatted(3) + "302 B WING", null);
        texts.put(PAYER.formatted(4) + "FLAT 301", null);
        texts.put(PAYER.formatted(5) + "302 MAINT", "A-302");
        onePressRecordsOnlyWhatIsSure(texts, "ROUND2");
        assertThat(w.openLines()).isEqualTo(13);
    }

    /** O-1: where wings are numbers, a date, a time or a period is no flat. */
    @Test
    void aDateIsNoFlatWhereWingsAreNumbers() throws Exception {
        for (String wing : new String[] {"1", "11"}) {
            String flat = w.api.flat(w.admin, w.api.wing(w.admin, wing), "12");
            w.flats.put(wing + "-12", flat);
            w.own(flat, "Owner of " + (wing.equals("1") ? "One" : "Eleven"), "2018-01-01");
        }
        Map<String, String> texts = new LinkedHashMap<>();
        texts.put("PAID ON 1-12", null);
        texts.put("HALL BOOKING 11-12 AM", null);
        texts.put("RENT FOR 11-12 2026", null);
        texts.put("MAINT FLAT 11-12", "11-12");
        texts.put("FLAT NO 1-12 DEC", "1-12");
        onePressRecordsOnlyWhatIsSure(texts, "WINGS");
    }

    /** BUG-3: ten payments of different flats and days are typed from the phones of the payers; then comes the statement of a bank that fills every reference up to 20 places. */
    @Test
    void tenTypedPaymentsAndABankThatPadsEveryReference() throws Exception {
        String[] labels = {"A-301", "A-302", "B-302"};
        for (int i = 0; i < 10; i++) {
            w.payByHand(labels[i % 3], (300 + i) + ".00", LocalDate.of(2026, 12, i % 2 == 0 ? 8 : 1), "6349000001" + (10 + i));
        }
        // the remark names the right flat, no flat or another flat; lines 10 and 11 are new money
        String[] remark = {"A-301", "MAINT", "A-301", "A-301", "MAINT", "A-302", "A-301", "A-302", "MAINT", "A-301", "B-302", "A-302"};
        byte[] file = csv(IntStream.range(0, 12).mapToObj(i -> "08/12/2026|UPI/CR/6349000001" + (10 + i) + "/SOMEBODY/ABCD/" + remark[i] + "|000000006349000001" + (10 + i) + "|" + (300 + i) + ".00").toArray(String[]::new));
        String st = w.upload(file);
        Map<Integer, JsonNode> lines = w.lines(st);
        for (int i = 0; i < 10; i++) {
            JsonNode line = lines.get(i + 2);
            assertThat(line.get("ticked").asBoolean()).as(line.toString()).isFalse();
            assertThat(line.get("known").isNull()).as("the receipt is shown: " + line).isFalse();
        }
        assertThat(w.record(st).get("recordedPayments").asInt()).isEqualTo(2);
        assertThat(w.owner.queryForObject("select count(*) || ' ' || sum(amount) from payment where society_id = ?", String.class, w.society())).isEqualTo("12 3666.00");
        assertThat(w.lines(w.upload(file))).as("the same file again").isEmpty();

        // F-005: now the payment that HSP recorded with zeros is typed by hand without them
        String form = StatementsApi.form(w.flats.get("B-302"), "310.00", "UPI", LocalDate.of(2026, 12, 9), "634900000120", null, null, null, "Somebody", null);
        w.api.pay(w.treasurer, form).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PAYMENT_REFERENCE_USED")).andExpect(jsonPath("$.flatLabel").value("B-302"));
        assertThat(w.owner.queryForObject("select count(*) from payment where society_id = ?", Long.class, w.society())).isEqualTo(12);
        // a reference that only looks near asks nothing
        w.payByHand("B-302", "310.00", LocalDate.of(2026, 12, 9), "634900000129");
        w.payByHand("B-302", "311.00", LocalDate.of(2026, 12, 9), "6349000001");
    }
}
