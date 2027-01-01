package com.hsp.statement;

import static com.hsp.statement.StatementsApi.LINES;
import static com.hsp.statement.StatementsApi.body;
import static com.hsp.statement.StatementsApi.csv;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.statement.service.RememberedPayers;
import java.math.BigDecimal;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.JsonNode;

/**
 * F-012.1 T-12c (design 14.6, A-8): a fault of the server at one line. The fault comes in the last step of a line, when its payment is made and everything is still in one transaction.
 */
@ExtendWith(OutputCaptureExtension.class)
class LineFaultIT extends AbstractIntegrationTest {

    private static final BigDecimal FAULTY = new BigDecimal("105.00");

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired MutableClock clock;
    @MockitoSpyBean RememberedPayers payers;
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

    /** 12 lines of 100.00 to 111.00; the sixth is the one with the fault. */
    private String twelveLines() throws Exception {
        return w.upload(csv(IntStream.range(0, 12).mapToObj(i -> "03/12/2026|UPI/CR/634200000" + (100 + i) + "/QUOKKA SINGH/ABCD/quokka" + i + "@bank/A-301|REF77700" + (10 + i) + "|" + (100 + i) + ".00").toArray(String[]::new)));
    }

    private static List<String> outcomes(JsonNode run) {
        return run.get("results").valueStream().map(r -> r.get("outcome").asString() + (r.get("reason").isNull() ? "" : " " + r.get("reason").asString())).toList();
    }

    private void fault(Runnable how) {
        doAnswer(call -> {
            call.callRealMethod();
            how.run();
            return null;
        }).when(AopTestUtils.<RememberedPayers>getTargetObject(payers)).learn(argThat(l -> l != null && l.getAmount().compareTo(FAULTY) == 0), any());
    }

    private JsonNode next(String run) throws Exception {
        return body(w.next(w.treasurer, run).andExpect(status().isOk()));
    }

    @Test
    void theStepEndsAtTheFaultyLineAndTheNextOneGoesOn(CapturedOutput output) throws Exception {
        String st = twelveLines();
        String run = w.run(w.treasurer, st);
        fault(() -> {
            throw new IllegalStateException("could not save quokka5@bank REF7770015 105.00");
        });
        JsonNode stopped = next(run);
        assertThat(stopped.get("stopped").asString()).isEqualTo("LINE_FAULT");
        assertThat(outcomes(stopped)).containsExactly("RECORDED", "RECORDED", "RECORDED", "RECORDED", "RECORDED", "FAILED SERVER_FAULT");
        assertThat(stopped.get("failedLines").asInt()).isEqualTo(1);
        assertThat(stopped.get("remaining").asInt()).isEqualTo(6);
        assertThat(stopped.get("finished").asBoolean()).isFalse();
        assertThat(w.payments()).isEqualTo(5);
        JsonNode line = w.lines(st).values().stream().filter(l -> l.get("amount").asString().equals("105.00")).findFirst().orElseThrow();
        assertThat(line.get("state").asString()).as("it stays ready, with the reason on it").isEqualTo("MATCHED");
        assertThat(line.get("ticked").asBoolean()).isTrue();
        assertThat(line.get("lastFailure").asString()).isEqualTo("SERVER_FAULT");
        assertThat(line.get("parts").valueStream().filter(p -> !p.get("paymentId").isNull())).isEmpty();
        w.booksAreRight();

        JsonNode rest = next(run);
        assertThat(rest.get("stopped").isNull()).isTrue();
        assertThat(outcomes(rest)).hasSize(6).containsOnly("RECORDED");
        assertThat(rest.get("finished").asBoolean()).isTrue();
        assertThat(w.payments()).isEqualTo(11);

        // the next run tries it again; "not now" ends it
        String again = w.run(w.treasurer, st);
        assertThat(outcomes(next(again))).containsExactly("FAILED SERVER_FAULT");
        JsonNode now = w.lines(st).get(line.get("rowNumber").asInt());
        JsonNode held = body(w.api.patch(w.treasurer, LINES + "/" + line.get("id").asString(), "{\"version\":" + now.get("version") + ",\"hold\":true}").andExpect(status().isOk()));
        assertThat(held.get("lastFailure").isNull()).isTrue();
        assertThat(w.summary(st).get("payments").asInt()).isZero();

        // AC-11.5: one entry for each fault, with the run and the line and without anything of the line
        List<String> log = output.getAll().lines().filter(l -> l.contains("could not be recorded run=")).toList();
        assertThat(log).hasSize(2).allSatisfy(l -> assertThat(l).contains("ERROR").contains(line.get("id").asString()).contains("IllegalStateException"));
        assertThat(output.getAll().toLowerCase(java.util.Locale.ROOT)).doesNotContain("quokka").doesNotContain("ref77700");
    }

    /** The payment is in the books and only the answer failed: the line is not touched. */
    @Test
    void aFaultAfterTheCommitIsNoFailure() throws Exception {
        String st = twelveLines();
        String run = w.run(w.treasurer, st);
        fault(() -> TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                throw new IllegalStateException("the connection was lost");
            }
        }));
        JsonNode stopped = next(run);
        assertThat(stopped.get("stopped").asString()).isEqualTo("LINE_FAULT");
        assertThat(outcomes(stopped)).containsExactly("RECORDED", "RECORDED", "RECORDED", "RECORDED", "RECORDED", "RECORDED");
        assertThat(stopped.get("results").get(5).get("receiptNumbers")).as("what the row says").hasSize(1);
        assertThat(stopped.get("failedLines").asInt()).isZero();
        assertThat(w.payments()).isEqualTo(6);
        w.booksAreRight();
        assertThat(outcomes(next(run))).hasSize(6).containsOnly("RECORDED");
        assertThat(w.payments()).isEqualTo(12);
    }

    /** A fault of everything: the mark cannot be written either. Then the answer is an error, and the line waits as before. */
    @Test
    void whenTheMarkCannotBeWrittenNothingHasChanged() throws Exception {
        String st = twelveLines();
        String run = w.run(w.treasurer, st);
        fault(() -> {
            throw new IllegalStateException("the first fault");
        });
        w.owner.update("create or replace function test_refuse() returns trigger language plpgsql as 'begin raise exception ''the disk is full''; end'");
        w.owner.update("create trigger test_refuse before update on statement_line for each row when (new.last_failure = 'SERVER_FAULT' and new.society_id = '" + w.society() + "') execute function test_refuse()");
        try {
            w.next(w.treasurer, run).andExpect(status().isInternalServerError());
        } finally {
            w.owner.update("drop trigger test_refuse on statement_line");
        }
        w.booksAreRight();
        JsonNode read = body(w.api.get(w.treasurer, StatementsApi.RUNS + "/" + run).andExpect(status().isOk()));
        assertThat(read.get("recordedLines").asInt()).isEqualTo(5);
        assertThat(read.get("failedLines").asInt()).isZero();
        assertThat(read.get("remaining").asInt()).isEqualTo(7);
        assertThat(w.payments()).isEqualTo(5);
    }
}
