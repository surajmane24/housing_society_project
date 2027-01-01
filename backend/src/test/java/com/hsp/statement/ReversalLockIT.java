package com.hsp.statement;

import static com.hsp.statement.StatementsApi.body;
import static com.hsp.statement.StatementsApi.csv;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.sql.Connection;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;

/**
 * F-012.1 T-20 (A-11, design 15.3): a reversal takes the lock of the statement lines before the billing lock. While it waits for a long matching it holds nothing that a payment
 * needs. The tests hold the locks themselves, so nothing depends on the speed of the computer.
 */
class ReversalLockIT extends AbstractIntegrationTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 3);

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired MutableClock clock;

    private final ExecutorService pool = Executors.newCachedThreadPool();
    private StatementWorld w;
    private LoggedIn colleague;
    private String linesLock;
    private String billingLock;

    @BeforeEach
    void society() throws Exception {
        w = new StatementWorld(mvc, login, clock);
        colleague = colleague();
        linesLock = "statement-lines:" + w.society();
        billingLock = "billing:" + w.society();
    }

    @AfterEach
    void end() {
        pool.shutdownNow();
        clock.reset();
    }

    private record Answer(int status, String body, long ms) {}

    private static Answer timed(Callable<MockHttpServletResponse> call) throws Exception {
        long from = System.nanoTime();
        MockHttpServletResponse r = call.call();
        return new Answer(r.getStatus(), r.getContentAsString(), (System.nanoTime() - from) / 1_000_000);
    }

    private LoggedIn colleague() {
        return login.active(w.admin.society(), Set.of(Role.TREASURER));
    }

    private MockHttpServletResponse reverse(LoggedIn who, String payment) throws Exception {
        return w.api.post(who, "/api/v1/payments/" + payment + "/reverse", "{\"kind\":\"ENTERED_BY_MISTAKE\",\"reason\":\"Typed for the wrong flat\",\"version\":0}").andReturn().getResponse();
    }

    private MockHttpServletResponse hold(LoggedIn who, JsonNode line, boolean on) throws Exception {
        return w.api.patch(who, StatementsApi.LINES + "/" + line.get("id").asString(), "{\"version\":" + line.get("version") + ",\"hold\":" + on + "}").andReturn().getResponse();
    }

    private String statusOf(String payment) {
        return w.owner.queryForObject("select status from payment where id = ?::uuid", String.class, payment);
    }

    /** I-1: a matching or a saving holds the lines for as long as it likes; only the reversal waits for it. */
    @Test
    void paymentsDoNotWaitBehindAReversalThatWaitsForTheLines() throws Exception {
        String paid = w.payByHand("A-301", "40.00", StatementWorld.TODAY, "BEFORE0001");
        Future<MockHttpServletResponse> reversal;
        try (Connection matching = OwnerJdbc.holding(OwnerJdbc.lockOn(linesLock))) {
            reversal = pool.submit(() -> reverse(colleague, paid));
            await().atMost(Duration.ofSeconds(20)).until(() -> OwnerJdbc.waitingFor(linesLock) == 1);
            for (String flat : List.of("A-301", "A-302")) {
                Answer payment = timed(() -> w.api.pay(w.treasurer, StatementsApi.form(w.flats.get(flat), "50.00", "UPI", StatementWorld.TODAY, "BESIDE" + flat.replace("-", "0"), null, null, null, "Somebody", null))
                        .andReturn().getResponse());
                assertThat(payment.status()).as("%s at the first press: %s", flat, payment.body()).isEqualTo(201);
                assertThat(payment.ms()).as("ms").isLessThan(2_000);
            }
            assertThat(reversal.isDone()).as("the reversal waits").isFalse();
            assertThat(OwnerJdbc.isHeld(billingLock)).as("and has no lock of the bills").isFalse();
            matching.rollback();
        }
        assertThat(reversal.get(1, TimeUnit.MINUTES).getStatus()).isEqualTo(200);
        assertThat(statusOf(paid)).isEqualTo("REVERSED");
        w.booksAreRight();
    }

    /** I-2: the matching saw the payment, writes "already recorded" and ends only after the reversal has begun. The line is not left behind a reversed receipt. */
    @Test
    void whatAMatchingHidWhileTheReversalWaitedIsOpenAgain() throws Exception {
        String statement = w.upload(csv("03/12/2026|NEFT SOMEBODY A-301|HIDDEN0001|3500.00"));
        Map<String, Object> open = row();
        String paid = w.payByHand("A-301", "3500.00", DAY, "HIDDEN0001");
        w.match(statement);
        assertThat(w.only(statement).get("state").asString()).isEqualTo("ALREADY_RECORDED");
        long hiddenCount = w.openLines();
        String hide = writing(row());
        w.owner.update(writing(open)); // as before this look: the row that the held transaction matches
        assertThat(w.openLines()).isEqualTo(hiddenCount + 1);

        Future<MockHttpServletResponse> reversal;
        try (Connection matching = OwnerJdbc.holding(OwnerJdbc.lockOn(linesLock), hide)) {
            reversal = pool.submit(() -> reverse(colleague, paid));
            await().atMost(Duration.ofSeconds(20)).until(() -> OwnerJdbc.waitingFor(linesLock) == 1);
            matching.commit();
        }
        assertThat(reversal.get(1, TimeUnit.MINUTES).getStatus()).isEqualTo(200);
        JsonNode line = w.only(statement);
        assertThat(line.get("state").asString()).isEqualTo("CHECK");
        assertThat(line.get("known").get("why").asString()).isEqualTo("RECEIPT_REVERSED");
        assertThat(w.openLines()).isEqualTo(hiddenCount + 1);
        w.booksAreRight();
    }

    private Map<String, Object> row() {
        return w.owner.queryForMap("select state, flat_id, match::text as match, known_payment_id, received_from, received_from_source from statement_line where society_id = ?", w.society());
    }

    private String writing(Map<String, Object> row) {
        List<String> set = new ArrayList<>(List.of("version = version + 1"));
        row.forEach((column, value) -> set.add(column + " = " + (value == null ? "null" : "'" + value.toString().replace("'", "''") + "'")));
        return "update statement_line set " + String.join(", ", set) + " where society_id = '" + w.society() + "'";
    }

    /** I-3, first half: behind a billing write that ends in time the reversal gets its turn; it has the lines already. */
    @Test
    void aReversalHasTheLinesBeforeItTriesForTheBills() throws Exception {
        String paid = w.payByHand("A-301", "40.00", StatementWorld.TODAY, "BEFORE0001");
        Future<MockHttpServletResponse> reversal;
        try (Connection billing = OwnerJdbc.holding(OwnerJdbc.lockOn(billingLock))) {
            reversal = pool.submit(() -> reverse(colleague, paid));
            await().atMost(Duration.ofMillis(2_500)).pollInterval(Duration.ofMillis(20)).until(() -> OwnerJdbc.isHeld(linesLock));
            assertThat(reversal.isDone()).as("it tries for the lock of the bills").isFalse();
            billing.rollback();
        }
        assertThat(reversal.get(1, TimeUnit.MINUTES).getStatus()).isEqualTo(200);
        assertThat(OwnerJdbc.isHeld(linesLock)).isFalse();
    }

    /** I-3, second half: behind a longer one it is refused, has changed nothing and leaves no lock behind. */
    @Test
    void aReversalThatGivesUpLeavesTheLinesFree() throws Exception {
        String statement = w.upload(csv("03/12/2026|UPI A-301|AFTER00001|3500.00"));
        String paid = w.payByHand("A-302", "40.00", StatementWorld.TODAY, "BEFORE0001");
        try (Connection billing = OwnerJdbc.holding(OwnerJdbc.lockOn(billingLock))) {
            Answer refused = timed(() -> reverse(colleague, paid));
            assertThat(refused.status()).isEqualTo(409);
            assertThat((String) StatementsApi.JSON.readTree(refused.body()).get("code").asString()).isEqualTo("BILLING_BUSY");
            assertThat(refused.ms()).isBetween(2_900L, 10_000L);
            assertThat(statusOf(paid)).isEqualTo("RECORDED");
            Answer change = timed(() -> hold(w.treasurer, w.only(statement), true));
            assertThat(change.status()).as(change.body()).isEqualTo(200);
            assertThat(change.ms()).as("ms").isLessThan(2_000);
            billing.rollback();
        }
        assertThat(reverse(colleague, paid).getStatus()).as("the next press").isEqualTo(200);
        w.booksAreRight();
    }

    /** I-5: a run, the matching, reversals of its receipts and of receipts typed by hand, and changes of lines, all at once. Nobody hangs, and what was taken back is asked for. */
    @Test
    void everythingAtOnce() throws Exception {
        int ready = 60;
        int typed = 8;
        String recorded = w.upload(csv(IntStream.range(0, ready).mapToObj(i -> "03/12/2026|UPI " + List.of("A-301", "A-302", "B-302").get(i % 3) + "|RUN000" + (1000 + i) + "|" + (i + 1) + ".00")
                .toArray(String[]::new)));
        String other = w.upload(csv(IntStream.range(0, typed + 4).mapToObj(i -> "04/12/2026|NEFT SOMEBODY|OTHER0" + (1000 + i) + "|" + (900 + i) + ".00").toArray(String[]::new)));
        List<String> byHand = new ArrayList<>();
        for (int i = 0; i < typed; i++) {
            byHand.add(w.payByHand("A-301", (900 + i) + ".00", LocalDate.of(2026, 12, 4), "OTHER0" + (1000 + i)));
        }
        w.match(other);
        assertThat(w.lines(other).values().stream().filter(l -> l.get("state").asString().equals("ALREADY_RECORDED"))).hasSize(typed);

        List<Integer> statuses = Collections.synchronizedList(new ArrayList<>());
        List<Integer> reversals = Collections.synchronizedList(new ArrayList<>());
        List<String> reversed = Collections.synchronizedList(new ArrayList<>());
        LoggedIn changer = colleague();
        String run = w.run(w.treasurer, recorded);
        Future<JsonNode> recorder = pool.submit(() -> {
            JsonNode step;
            do {
                MockHttpServletResponse r = w.next(w.treasurer, run).andReturn().getResponse();
                statuses.add(r.getStatus());
                step = StatementsApi.JSON.readTree(r.getContentAsString());
            } while (!step.get("finished").asBoolean());
            return step;
        });
        // one receipt of the run as soon as there is one, then one typed by hand, and so on
        Future<?> reverser = pool.submit(() -> {
            for (int i = 0; i < typed; i++) {
                String ofTheRun = await().atMost(Duration.ofSeconds(30)).pollInterval(Duration.ofMillis(10)).until(() -> w.owner.queryForList(
                        "select payment_id::text from statement_line_part where society_id = ? and status = 'RECORDED' order by created_at desc limit 1", String.class, w.society()).stream().findFirst().orElse(""),
                        id -> !id.isEmpty());
                for (String payment : List.of(ofTheRun, byHand.get(i))) {
                    reversals.add(reverse(colleague, payment).getStatus());
                    reversed.add(payment);
                }
            }
            return null;
        });
        Future<?> matching = pool.submit(() -> {
            LoggedIn matcher = colleague();
            for (int i = 1; !recorder.isDone() || !reverser.isDone(); i++) {
                matcher = i % 15 == 0 ? colleague() : matcher; // one person opens 20 statements in a minute at most
                statuses.add(w.api.post(matcher, StatementsApi.API + "/" + (i % 2 == 0 ? recorded : other) + "/match", "").andReturn().getResponse().getStatus());
            }
            return null;
        });
        Future<?> changing = pool.submit(() -> {
            for (int i = 0; !recorder.isDone() || !reverser.isDone(); i++) {
                JsonNode free = body(w.api.get(changer, StatementsApi.API + "/" + other + "/lines?size=100&tab=NO_MATCH")).get("items");
                if (!free.isEmpty()) {
                    statuses.add(hold(changer, free.get(i % free.size()), i % 2 == 0).getStatus());
                }
            }
            return null;
        });
        for (Future<?> f : List.of(recorder, reverser, matching, changing)) {
            f.get(2, TimeUnit.MINUTES);
        }

        assertThat(reversals).as("reversals").hasSize(2 * typed).allMatch(s -> s == 200);
        assertThat(statuses).as("200, or a line that somebody else changed").isNotEmpty().allMatch(s -> s == 200 || s == 409);
        assertThat(recorder.get().get("failedLines").asInt()).isZero();
        assertThat(recorder.get().get("recordedLines").asInt()).isEqualTo(ready);
        assertThat(w.owner.queryForObject("select count(*) from payment where id::text in ('" + String.join("','", reversed) + "') and status = 'REVERSED'", Integer.class)).isEqualTo(2 * typed);
        assertThat(w.lines(recorded).values().stream().filter(l -> l.get("state").asString().equals("CHECK") && "RECEIPT_REVERSED".equals(l.path("known").path("why").asString(""))))
                .as("lines of the run that ask again").hasSize(typed);
        // a line that a receipt typed by hand hid asks at once; a matching after that looks at it as at any other line
        assertThat(w.lines(other).values()).as("open again").hasSize(typed + 4).allMatch(l -> List.of("CHECK", "NO_MATCH").contains(l.get("state").asString()));
        assertThat(w.owner.queryForObject("select count(*) from statement_line where society_id = ? and known_payment_id::text in ('" + String.join("','", reversed) + "') and state = 'ALREADY_RECORDED'",
                Integer.class, w.society())).as("a line behind a reversed receipt").isZero();
        w.booksAreRight();
        assertThat(w.payments()).as("one payment for each line").isEqualTo(ready);
    }
}
