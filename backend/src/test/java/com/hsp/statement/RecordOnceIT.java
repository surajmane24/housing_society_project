package com.hsp.statement;

import static com.hsp.statement.StatementWorld.stamp;
import static com.hsp.statement.StatementsApi.LINES;
import static com.hsp.statement.StatementsApi.body;
import static com.hsp.statement.StatementsApi.csv;
import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;

/** F-012.1 AC-7.5, BR-10: whoever presses whatever at the same moment, a line is one payment. Real requests on real threads and a real database. */
class RecordOnceIT extends AbstractIntegrationTest {

    private static final int LINE_COUNT = 12;

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired MutableClock clock;
    StatementWorld w;
    private final ExecutorService pool = Executors.newFixedThreadPool(8);

    @BeforeEach
    void society() throws Exception {
        w = new StatementWorld(mvc, login, clock);
    }

    @AfterEach
    void stop() {
        pool.shutdownNow();
        clock.reset();
    }

    private LoggedIn treasurer() {
        return login.active(w.admin.society(), Set.of(Role.TREASURER));
    }

    private String lines(int round) throws Exception {
        return w.upload(csv(IntStream.range(0, LINE_COUNT).mapToObj(i -> "03/12/2026|UPI " + List.of("A-301", "A-302", "B-302").get(i % 3) + "|R" + (100 + round) + "00" + (10 + i) + "|" + (round * 20 + i + 1) + ".00")
                .toArray(String[]::new)));
    }

    private void eachLineOnce(String statement, String at) {
        assertThat(w.owner.queryForList("select (select count(*) from payment p where p.society_id = l.society_id and p.reference = l.reference and p.amount = l.amount) from statement_line l where l.statement_id = ?::uuid",
                Long.class, statement)).as(at).hasSize(LINE_COUNT).containsOnly(1L);
        w.booksAreRight();
    }

    private <T> List<T> together(List<Callable<T>> all) throws Exception {
        List<T> out = new ArrayList<>();
        for (Future<T> f : pool.invokeAll(all)) {
            out.add(f.get());
        }
        return out;
    }

    private MockHttpServletResponse start(LoggedIn who, String statement, String key, String confirmed) throws Exception {
        return w.start(who, statement, key, confirmed).andReturn().getResponse();
    }

    /** Presses, confirms again what changed, goes on until nothing is ready; as a person in front of the screen. */
    private int recordAll(LoggedIn who, String statement) throws Exception {
        int recorded = 0;
        for (int press = 0; press < 9; press++) {
            JsonNode seen = body(w.api.get(who, StatementsApi.API + "/" + statement + "/record-summary"));
            if (seen.get("payments").asInt() == 0) {
                return recorded;
            }
            MockHttpServletResponse started = start(who, statement, UUID.randomUUID().toString(), stamp(seen));
            if (started.getStatus() == 409) {
                continue;
            }
            assertThat(started.getStatus()).as(started.getContentAsString()).isEqualTo(201);
            String run = StatementsApi.JSON.readTree(started.getContentAsString()).get("id").asString();
            for (int i = 0; i < 20; i++) {
                MockHttpServletResponse step = w.next(who, run).andReturn().getResponse();
                assertThat(step.getStatus()).as(step.getContentAsString()).isEqualTo(200);
                JsonNode r = StatementsApi.JSON.readTree(step.getContentAsString());
                recorded += (int) r.get("results").valueStream().filter(x -> x.get("outcome").asString().equals("RECORDED")).count();
                if (r.get("finished").asBoolean()) {
                    break;
                }
            }
        }
        return recorded;
    }

    /** Two Treasurers with the same statement open, each with his own confirmation. */
    @Test
    void twoPeoplePressAtTheSameMoment() throws Exception {
        int both = 0;
        for (int round = 0; round < 8; round++) {
            String statement = lines(round);
            LoggedIn a = treasurer();
            LoggedIn b = treasurer();
            List<Integer> recorded = together(List.of(() -> recordAll(a, statement), () -> recordAll(b, statement)));
            both += recorded.get(0) > 0 && recorded.get(1) > 0 ? 1 : 0;
            assertThat(recorded.get(0) + recorded.get(1)).as("round %d: each line was recorded by one of them", round).isEqualTo(LINE_COUNT);
            eachLineOnce(statement, "round " + round);
        }
        System.out.println("F-012.1 two people press Record: in " + both + " of 8 rounds both recorded some of the lines");
    }

    /** A double click: the same key twice at once is one run. */
    @Test
    void theSamePressTwiceIsOneRun() throws Exception {
        for (int round = 0; round < 6; round++) {
            String statement = lines(round);
            LoggedIn who = treasurer();
            String confirmed = stamp(w.summary(statement));
            String key = UUID.randomUUID().toString();
            List<MockHttpServletResponse> answers = together(List.of(() -> start(who, statement, key, confirmed), () -> start(who, statement, key, confirmed), () -> start(who, statement, key, confirmed)));
            assertThat(answers.stream().map(MockHttpServletResponse::getStatus)).as("round %d", round).containsExactlyInAnyOrder(201, 200, 200);
            Set<String> ids = new java.util.HashSet<>();
            for (MockHttpServletResponse a : answers) {
                ids.add(StatementsApi.JSON.readTree(a.getContentAsString()).get("id").asString());
            }
            assertThat(ids).hasSize(1);
            // and the same step asked for three times at once, after a connection that seemed lost
            String run = ids.iterator().next();
            together(List.<Callable<Integer>>of(() -> w.next(who, run).andReturn().getResponse().getStatus(), () -> w.next(who, run).andReturn().getResponse().getStatus(),
                    () -> w.next(who, run).andReturn().getResponse().getStatus())).forEach(s -> assertThat(s).isEqualTo(200));
            JsonNode end = body(w.next(who, run));
            assertThat(end.get("finished").asBoolean()).isTrue();
            assertThat(end.get("recordedLines").asInt() + end.get("failedLines").asInt()).isEqualTo(LINE_COUNT);
            eachLineOnce(statement, "round " + round);
        }
    }

    /** A colleague types the payments of the same lines by hand while the run goes on: the line or the hand, never both. */
    @Test
    void aPaymentTypedDuringTheRun() throws Exception {
        TreeMap<String, Integer> outcomes = new TreeMap<>();
        for (int round = 0; round < 5; round++) {
            String statement = lines(round);
            int r = round;
            LoggedIn runs = treasurer();
            LoggedIn types = treasurer();
            String run = w.run(runs, statement);
            List<String> steps = together(List.of(() -> w.next(runs, run).andReturn().getResponse().getContentAsString(), () -> {
                for (int i = LINE_COUNT - 1; i >= 0; i--) { // from the other end, without the confirmation "the reference is used already"
                    w.api.pay(types, StatementsApi.form(w.flats.get(List.of("A-301", "A-302", "B-302").get(i % 3)), (r * 20 + i + 1) + ".00", "UPI", java.time.LocalDate.of(2026, 12, 3),
                            "R" + (100 + r) + "00" + (10 + i), null, null, null, "Somebody", null));
                }
                return "";
            }));
            StatementsApi.JSON.readTree(steps.getFirst()).get("results").forEach(x -> outcomes.merge(x.get("outcome").asString() + " " + x.get("reason"), 1, Integer::sum));
            eachLineOnce(statement, "round " + round);
        }
        System.out.println("F-012.1 payments typed during a run: " + outcomes);
        assertThat(outcomes.keySet()).isSubsetOf("RECORDED null", "FAILED \"ALREADY_RECORDED\"");
    }

    /** Another person chooses other flats while the run goes on: what is recorded is what one of them confirmed, once. */
    @Test
    void aLineIsChangedDuringTheRun() throws Exception {
        int changed = 0;
        for (int round = 0; round < 5; round++) {
            String statement = lines(round);
            LoggedIn runs = treasurer();
            LoggedIn changes = treasurer();
            String run = w.run(runs, statement);
            List<JsonNode> all = new ArrayList<>(w.lines(statement).values());
            List<Integer> done = together(List.of(() -> w.next(runs, run).andReturn().getResponse().getStatus(), () -> {
                int n = 0;
                for (int i = LINE_COUNT - 1; i >= 0; i--) {
                    JsonNode l = all.get(i);
                    n += w.api.put(changes, LINES + "/" + l.get("id").asString() + "/flats",
                            "{\"version\":" + l.get("version") + ",\"parts\":[{\"flatId\":\"" + w.flats.get("B-302") + "\",\"amount\":" + l.get("amount") + "}]}").andReturn().getResponse().getStatus() == 200 ? 1 : 0;
                }
                return n;
            }));
            assertThat(done.getFirst()).isEqualTo(200);
            changed += done.get(1);
            assertThat(w.owner.queryForObject("select count(*) from statement_line where statement_id = ?::uuid and state = 'RECORDED' and chosen_at is not null", Long.class, statement))
                    .as("a changed line left the run").isZero();
            w.booksAreRight();
            recordAll(runs, statement);
            eachLineOnce(statement, "round " + round);
        }
        System.out.println("F-012.1 lines changed during a run: " + changed + " of " + 5 * LINE_COUNT);
    }

    /** E-6: the bills are busy, the step stops, and the run goes on later, also in a new session. */
    @Test
    void aStoppedRunGoesOn() throws Exception {
        String statement = lines(0);
        String run = w.run(w.treasurer, statement);
        try (Connection held = OwnerJdbc.dataSource().getConnection()) {
            held.setAutoCommit(false);
            held.createStatement().execute("select pg_advisory_xact_lock(hashtextextended('billing:" + w.society() + "', 0))");
            JsonNode stopped = body(w.next(w.treasurer, run));
            assertThat(stopped.get("stopped").asString()).isEqualTo("BILLING_BUSY");
            assertThat(stopped.get("results")).isEmpty();
            assertThat(stopped.get("remaining").asInt()).isEqualTo(LINE_COUNT);
            assertThat(stopped.get("finished").asBoolean()).isFalse();
            held.rollback();
        }
        assertThat(w.payments()).isZero();
        // stopped in the middle: the lock is taken away while the step runs
        Future<JsonNode> step = pool.submit(() -> body(w.next(w.treasurer, run)));
        JsonNode middle;
        try (Connection held = OwnerJdbc.dataSource().getConnection()) {
            held.setAutoCommit(false);
            while (w.payments() < 2) {
                Thread.sleep(5);
            }
            held.createStatement().execute("select pg_advisory_xact_lock(hashtextextended('billing:" + w.society() + "', 0))");
            middle = step.get();
            held.rollback();
        }
        w.booksAreRight();
        System.out.println("F-012.1 stopped in the middle after " + middle.get("recordedLines") + " of " + LINE_COUNT + " lines");
        JsonNode end = body(w.next(w.treasurer, run));
        assertThat(end.get("stopped").isNull()).isTrue();
        assertThat(end.get("recordedLines").asInt()).isEqualTo(LINE_COUNT);
        assertThat(end.get("recordedPayments").asInt()).isEqualTo(LINE_COUNT);
        eachLineOnce(statement, "after the stop");
    }
}
