package com.hsp.statement;

import static com.hsp.statement.StatementsApi.API;
import static com.hsp.statement.StatementsApi.LINES;
import static com.hsp.statement.StatementsApi.body;
import static com.hsp.statement.StatementsApi.csv;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.statement.service.StatementCleanupJob;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;

/** F-012.1 T-12: no text of a bank statement in a log or an audit row (AC-11.5, AC-11.6), and what the nightly clean-up leaves working (AC-11.3). */
@ExtendWith(OutputCaptureExtension.class)
class StatementLogIT extends AbstractIntegrationTest {

    /** The texts of the made-up file and what a person types for it. */
    private static final List<String> SECRETS = List.of("zebra traders", "quokka", "quokka@bank", "REF77777", "typed person", "REF88888", "note about", "badvalue", "4321 holder", "secretfile");

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired MutableClock clock;
    @Autowired StatementCleanupJob job;
    StatementWorld w;

    @BeforeEach
    void society() throws Exception {
        w = new StatementWorld(mvc, login, clock);
    }

    @AfterEach
    void today() {
        clock.reset();
    }

    private JsonNode ok(org.springframework.test.web.servlet.ResultActions a) throws Exception {
        return body(a.andExpect(status().is2xxSuccessful()));
    }

    @Test
    void nothingOfTheBankIsLoggedOrAudited(CapturedOutput output) throws Exception {
        byte[] good = ("Account holder,4321 holder\n" + new String(csv("03/12/2026|UPI/CR/633700000001/QUOKKA SINGH/ABCD/quokka@bank/A-301|REF77777A|100.00", "04/12/2026|ZEBRA TRADERS||200.00",
                "05/12/2026|ZEBRA TRADERS A-302|REF77777B|300.00", "06/12/2026|ZEBRA TRADERS INTEREST||5.00"), StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8);
        byte[] bad = csv("03/12/2026|ZEBRA TRADERS|REF77777C|badvalue");
        Logger root = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        Level before = root.getLevel();
        int start = output.getAll().length();
        root.setLevel(Level.TRACE);
        String st;
        try {
            JsonNode seen = w.api.seen(w.treasurer, w.account, good);
            st = ok(w.api.save(w.treasurer, java.util.UUID.randomUUID().toString(), good, "secretfile quokka.csv", StatementsApi.confirmed(w.account, seen))).get("id").asString();
            w.api.preview(w.treasurer, w.account, bad, null);
            w.api.preview(w.treasurer, w.account, "ZEBRA TRADERS".getBytes(StandardCharsets.UTF_8), null).andExpect(status().is4xxClientError());
            w.match(st);
            Map<Integer, JsonNode> l = w.lines(st);
            JsonNode two = l.values().stream().filter(x -> x.get("amount").asString().equals("200.00")).findFirst().orElseThrow();
            two = ok(w.api.patch(w.treasurer, LINES + "/" + two.get("id").asString(), "{\"version\":" + two.get("version") + ",\"reference\":\"REF88888A\",\"receivedFrom\":\"Typed Person\"}"));
            w.api.patch(w.treasurer, LINES + "/" + two.get("id").asString(), "{\"version\":" + two.get("version") + ",\"receivedFrom\":\"Typed Person \\u202e\",\"reference\":\"REF88888-\"}").andExpect(status().isBadRequest());
            ok(w.api.put(w.treasurer, LINES + "/" + two.get("id").asString() + "/flats", "{\"version\":" + two.get("version") + ",\"parts\":[{\"flatId\":\"" + w.flats.get("B-302") + "\",\"amount\":\"200.00\"}]}"));
            JsonNode five = l.values().stream().filter(x -> x.get("amount").asString().equals("5.00")).findFirst().orElseThrow();
            ok(w.api.post(w.treasurer, LINES + "/" + five.get("id").asString() + "/set-aside", "{\"version\":" + five.get("version") + ",\"reason\":\"OTHER\",\"note\":\"Note about zebra\"}"));
            assertThat(w.record(st).get("recordedLines").asInt()).isEqualTo(3);
            w.api.get(w.treasurer, "/api/v1/remembered-payers").andExpect(status().isOk());
        } finally {
            root.setLevel(before);
        }
        String log = output.getAll().substring(start).toLowerCase(Locale.ROOT);
        assertThat(log).as("the log was really at TRACE").contains("trace").contains("bank-statements");
        for (String secret : SECRETS) {
            assertThat(log.lines().filter(line -> line.contains(secret.toLowerCase(Locale.ROOT))).limit(3).map(line -> line.substring(0, Math.min(400, line.length())))).as("in the log: " + secret).isEmpty();
        }
        // AC-11.6: one row for each action, with counts and codes
        List<String> rows = w.owner.queryForList("select action || ' ' || detail::text from audit_log where society_id = ? and action like 'STATEMENT%' order by occurred_at", String.class, w.society());
        assertThat(rows.stream().map(r -> r.substring(0, r.indexOf(' ')))).containsExactly("STATEMENT_UPLOADED", "STATEMENT_LINE_SET_ASIDE", "STATEMENT_RECORD_STARTED");
        assertThat(rows.get(1)).endsWith("{\"reason\": \"OTHER\"}");
        assertThat(rows.get(2)).contains("\"lines\": 3").contains("\"payments\": 3").contains("\"total\": \"600.00\"");
        for (String secret : SECRETS) {
            assertThat(w.owner.queryForObject("select count(*) from audit_log where society_id = ? and action <> 'PAYMENT_RECORDED' and position(lower(?) in lower(detail::text)) > 0", Long.class, w.society(), secret)).as(secret)
                    .isZero();
        }
    }

    /** A fault of the database names the values of the row; the entry for the operator does not (design 14.6). */
    @Test
    void aFaultAtOneLineIsLoggedWithoutItsTexts(CapturedOutput output) throws Exception {
        String st = w.upload(csv("03/12/2026|UPI/CR/633700000001/QUOKKA SINGH/ABCD/quokka@bank/A-301|REF77777A|100.00"));
        String run = w.run(w.treasurer, st);
        w.owner.update("create or replace function test_refuse() returns trigger language plpgsql as 'begin raise exception ''refused % % %'', new.reference, new.received_from, new.amount; end'");
        w.owner.update("create trigger test_refuse before insert on payment for each row when (new.society_id = '" + w.society() + "') execute function test_refuse()");
        int start = output.getAll().length();
        try {
            assertThat(ok(w.next(w.treasurer, run)).get("stopped").asString()).isEqualTo("LINE_FAULT");
        } finally {
            w.owner.update("drop trigger test_refuse on payment");
        }
        String log = output.getAll().substring(start);
        assertThat(log.lines().filter(l -> l.contains("could not be recorded run=" + run))).singleElement().satisfies(l -> assertThat(l).contains("PSQLException at com.hsp.billing.service.PaymentService.record("));
        assertThat(log).doesNotContain("REF77777A").doesNotContain("Kulkarni").doesNotContain("100.00").doesNotContain("QUOKKA");
    }

    /** AC-11.3: after 12 months the texts are gone, and a line is still the same line and still found in the books. */
    @Test
    void withoutItsTextsALineIsStillKnown() throws Exception {
        byte[] file = csv("03/12/2026|UPI/CR/QUOKKA SINGH/quokka@bank/A-301|REF0000001|100.00", "04/12/2026|UPI A-302|REF0000002|200.00");
        String st = w.upload(file);
        w.owner.update("update bank_statement set uploaded_at = now() - interval '12 months 1 day' where id = ?::uuid", st);
        assertThat(job.run()).isGreaterThanOrEqualTo(2);
        JsonNode l = w.lines(st).get(2);
        assertThat(l.get("textsRemoved").asBoolean()).isTrue();
        assertThat(l.get("bankText").isNull()).isTrue();
        assertThat(l.get("reference").asString()).isEqualTo("REF0000001");
        assertThat(w.api.seen(w.treasurer, w.account, file).get("counts").get("alreadyKnown").asInt()).as("the same file").isEqualTo(2);
        w.payByHand("A-301", "100.00", LocalDate.of(2026, 12, 3), "REF0000001");
        assertThat(w.match(st).get("counts").get("alreadyRecorded").asInt()).as("AC-4.3 needs no text").isEqualTo(1);
        // and a statement that somebody deleted holds no text from that moment on, the job finds nothing to do there
        ok(w.api.get(w.treasurer, API + "/" + st));
    }
}
