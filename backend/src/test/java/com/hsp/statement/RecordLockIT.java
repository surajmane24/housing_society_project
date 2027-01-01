package com.hsp.statement;

import static com.hsp.statement.StatementsApi.body;
import static com.hsp.statement.StatementsApi.csv;
import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.billing.ChargesApi;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;

/** F-012.1 AC-7.6: while 500 lines are recorded, a colleague goes on with his work and nobody is refused. */
class RecordLockIT extends AbstractIntegrationTest {

    private static final int LINE_COUNT = 500;

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired MutableClock clock;

    @AfterEach
    void today() {
        clock.reset();
    }

    @Test
    void aLongRunLeavesRoomForTheOthers() throws Exception {
        StatementWorld w = new StatementWorld(mvc, login, clock);
        LoggedIn colleague = login.active(w.admin.society(), Set.of(Role.TREASURER, Role.SOCIETY_ADMIN));
        String statement = w.upload(csv(IntStream.range(0, LINE_COUNT).mapToObj(i -> "03/12/2026|UPI " + List.of("A-301", "A-302", "B-302").get(i % 3) + "|LOCK00" + (1000 + i) + "|" + (i + 1) + ".00").toArray(String[]::new)));
        String run = w.run(w.treasurer, statement);
        String flat = w.api.flat(w.admin, w.api.wing(w.admin, "D"), "1");
        ChargesApi charges = new ChargesApi(mvc);
        String form = ChargesApi.fixed("Lift repair", "250.00", LocalDate.of(2026, 12, 31), flat);
        String token = charges.token(colleague, form);
        int refused = 0;
        List<Long> waits = new ArrayList<>();
        long began = System.nanoTime();
        try (ExecutorService pool = Executors.newSingleThreadExecutor()) {
            Future<JsonNode> record = pool.submit(() -> {
                JsonNode step;
                do {
                    step = body(w.next(w.treasurer, run));
                    assertThat(step.get("stopped").isNull()).as("the run was refused").isTrue();
                } while (!step.get("finished").asBoolean());
                return step;
            });
            for (int i = 0; i < 50; i++) {
                int n = i;
                waits.add(timed(() -> w.api.pay(colleague, StatementsApi.form(w.flats.get("A-301"), "5000." + (10 + n), "UPI", LocalDate.of(2026, 12, 10), "TYPED000" + (10 + n), null, null, null, "Somebody", null)), 201));
            }
            waits.add(timed(() -> charges.issue(colleague, UUID.randomUUID().toString(), form, token), 201));
            // cancelling a bill does not wait for the lock: F-004 (its D-2) answers "billing is busy" at once, as it always did. So the colleague presses again
            String bill = w.owner.queryForObject("select id::text from bill where flat_id = ?::uuid", String.class, flat);
            String cancel = "{\"reason\":\"Wrong amount\",\"version\":" + body(w.api.get(colleague, "/api/v1/bills/" + bill)).get("version") + "}";
            while (w.api.post(colleague, "/api/v1/bills/" + bill + "/cancel", cancel).andReturn().getResponse().getStatus() != 200) {
                refused++;
                assertThat(refused).as("presses").isLessThan(40);
                Thread.sleep(100);
            }
            assertThat(record.isDone()).as("the run was still going on, or the test shows nothing").isFalse();
            JsonNode end = record.get();
            assertThat(end.get("recordedLines").asInt()).isEqualTo(LINE_COUNT);
            assertThat(end.get("failedLines").asInt()).isZero();
        }
        w.booksAreRight();
        long longest = waits.stream().mapToLong(Long::longValue).max().orElseThrow();
        System.out.println("F-012.1 500 lines in " + (System.nanoTime() - began) / 1_000_000 + " ms; 50 payments and a charge beside it, the longest took " + longest + " ms; a bill was cancelled after " + refused + " refusals");
        assertThat(longest).isLessThan(3000);
    }

    private interface Call {
        ResultActions send() throws Exception;
    }

    private static long timed(Call call, int expected) throws Exception {
        long from = System.nanoTime();
        assertThat(call.send().andReturn().getResponse().getStatus()).isEqualTo(expected);
        return (System.nanoTime() - from) / 1_000_000;
    }
}
