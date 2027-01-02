package com.hsp.statement;

import static com.hsp.statement.StatementsApi.csv;
import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.TestLogin;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;

/** F-012.1 T-23 (design 16): what the tester did through the server. Lines that may mean another flat stand beside sure ones, and one press records only the sure ones. */
class StatementSureSignIT extends AbstractIntegrationTest {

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

    /** BUG-1, BUG-2, BUG-5, O-2 with the flats and the bills of this society. */
    @Test
    void onlyTheSureLinesAreTickedAndRecorded() throws Exception {
        String bill = w.billNumber("A-301");
        String ending = w.billNumber("B-302").substring(8);
        List<String> sure = List.of("UPI/CR/634300000101/MEENA/ABCD/meena@bank/A-301", "NEFT CR MAINT A-302 DEC", "BILL " + bill);
        List<String> asked = List.of(
                "UPI/CR/634300000201/MEENA/ABCD/b302@b/MAINT", "UPI/CR/634300000202/MEENA/ABCD/b302@/MAINT", "UPI/CR/634300000203/MEENA/ABCD/meena.b302 @bank/MAINT", "UPI/CR/634300000204/MEENA/ABCD/b302@bank1/MAINT",
                "MAINT A-301 AND FLAT 302", "MAINT A-301 AND FLAT NO 302", "A-301 & A WING 302", "BILL " + bill + " AND " + ending, "BILL " + bill + " & 302",
                "BY TRF A / C 302", "REF N/A 302", "NEFT RETURN A-301", "REFUND MAINT A-302");
        List<String> all = java.util.stream.Stream.concat(sure.stream(), asked.stream()).toList();
        String st = w.upload(csv(IntStream.range(0, all.size()).mapToObj(i -> "03/12/2026|" + all.get(i) + "|SURE0000" + (10 + i) + "|" + (100 + i) + ".00").toArray(String[]::new)));
        JsonNode counts = w.match(st).get("counts");
        assertThat(counts.get("matched").asInt()).isEqualTo(sure.size());

        Map<Integer, JsonNode> lines = w.lines(st);
        assertThat(lines.values().stream().filter(l -> l.get("state").asString().equals("MATCHED")).map(l -> l.get("bankText").asString())).containsExactlyInAnyOrderElementsOf(sure);
        assertThat(w.summary(st).get("payments").asInt()).isEqualTo(sure.size());
        assertThat(lines.values().stream().filter(l -> l.get("bankText").asString().equals("NEFT RETURN A-301")).findFirst().orElseThrow().get("suggestions").toString()).contains("MONEY_BACK");

        assertThat(w.record(st).get("recordedPayments").asInt()).isEqualTo(sure.size());
        assertThat(w.payments()).isEqualTo(sure.size());
        assertThat(w.owner.queryForList("select flat_label || ' ' || amount from payment where society_id = ? order by amount", String.class, w.society())).containsExactly("A-301 100.00", "A-302 101.00", "A-301 102.00");
        assertThat(w.openLines()).isEqualTo(asked.size());
        w.booksAreRight();
    }

    /** Design 17.1: the text names another wing beside the label or beside a remembered payer, in a form nobody had listed. */
    @Test
    void aTextThatNamesAnotherWingIsNotTicked() throws Exception {
        String payer = "UPI/CR/634300000%d/SUNITA/ABCD/sunita@bank/";
        String first = w.upload(csv("02/12/2026|" + payer.formatted(301) + "A-302|WING000001|90.00"));
        assertThat(w.record(first).get("recordedPayments").asInt()).as("sunita@bank pays for A-302 from now on").isEqualTo(1);

        List<String> sure = List.of("MAINT A-WING A-301", payer.formatted(302) + "302 A-WING", payer.formatted(303) + "DEC", "B-302 B WING");
        List<String> asked = List.of("B-WING A-301", payer.formatted(304) + "302 B-WING", payer.formatted(305) + "302 B");
        List<String> all = java.util.stream.Stream.concat(asked.stream(), sure.stream()).toList();
        String st = w.upload(csv(IntStream.range(0, all.size()).mapToObj(i -> "03/12/2026|" + all.get(i) + "|WING0000" + (10 + i) + "|" + (100 + i) + ".00").toArray(String[]::new)));
        assertThat(w.match(st).get("counts").get("matched").asInt()).isEqualTo(sure.size());
        Map<Integer, JsonNode> lines = w.lines(st);
        assertThat(lines.values().stream().filter(l -> l.get("state").asString().equals("MATCHED")).map(l -> l.get("bankText").asString())).containsExactlyInAnyOrderElementsOf(sure);
        assertThat(w.summary(st).get("payments").asInt()).isEqualTo(sure.size());
        assertThat(lines.values().stream().filter(l -> l.get("bankText").asString().equals("B-WING A-301")).findFirst().orElseThrow().get("suggestions").toString()).contains("TEXT_NOT_CLEAR");

        assertThat(w.record(st).get("recordedPayments").asInt()).isEqualTo(sure.size());
        assertThat(w.owner.queryForList("select flat_label || ' ' || amount from payment where society_id = ? order by amount", String.class, w.society()))
                .containsExactly("A-302 90.00", "A-301 103.00", "A-302 104.00", "A-302 105.00", "B-302 106.00");
        assertThat(w.openLines()).isEqualTo(asked.size());
        w.booksAreRight();
    }

    /** Design 18.1: a wing word that the text does not explain, and the own number of a remembered payer with the wing of another flat, with signs and words nobody had listed. */
    @Test
    void aWingWordThatIsNotExplainedIsNotTicked() throws Exception {
        String payer = "UPI/CR/634300000%d/SUNITA/ABCD/sunita@bank/";
        String first = w.upload(csv("02/12/2026|" + payer.formatted(401) + "A-302|WORD000001|90.00"));
        assertThat(w.record(first).get("recordedPayments").asInt()).as("sunita@bank pays for A-302 from now on").isEqualTo(1);

        String ownNumber = payer.formatted(402) + "302,B";
        List<String> all = List.of("WING A-301", "WING, B A-301", payer.formatted(403) + "302, A", "A-301 TOWER TWO", "MAINT B-302 DEC", ownNumber, payer.formatted(404) + "302 MAINT");
        List<String> asked = List.of("WING, B A-301", "A-301 TOWER TWO", ownNumber);
        List<String> sure = all.stream().filter(text -> !asked.contains(text)).toList();
        String st = w.upload(csv(IntStream.range(0, all.size()).mapToObj(i -> "03/12/2026|" + all.get(i) + "|WORD0000" + (10 + i) + "|" + (100 + i) + ".00").toArray(String[]::new)));
        assertThat(w.match(st).get("counts").get("matched").asInt()).isEqualTo(sure.size());
        Map<Integer, JsonNode> lines = w.lines(st);
        assertThat(lines.values().stream().filter(l -> l.get("state").asString().equals("MATCHED")).map(l -> l.get("bankText").asString())).containsExactlyInAnyOrderElementsOf(sure);
        assertThat(w.summary(st).get("payments").asInt()).isEqualTo(sure.size());

        assertThat(w.record(st).get("recordedPayments").asInt()).isEqualTo(sure.size());
        assertThat(w.owner.queryForList("select flat_label || ' ' || amount from payment where society_id = ? order by amount", String.class, w.society()))
                .containsExactly("A-302 90.00", "A-301 100.00", "A-302 102.00", "B-302 104.00", "A-302 106.00");
        assertThat(w.openLines()).isEqualTo(asked.size());
        w.booksAreRight();
    }
}
