package com.hsp.common.limit;

import static com.hsp.common.testsupport.OwnerJdbc.holding;
import static com.hsp.common.testsupport.OwnerJdbc.lockOn;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.time.BusinessTime;
import com.hsp.society.service.SocietyService;
import com.hsp.statement.StatementsApi;
import com.jayway.jsonpath.JsonPath;
import java.sql.Connection;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * B-120 (AC-B120.5): while a change of a society holds a lock of the whole society, three requests of that society wait for it and the next one is refused at once.
 * The test holds the lock, so nothing depends on the speed of the computer.
 */
class SocietyWaitsIT extends AbstractIntegrationTest {

    /** A change behind each lock of a whole society that is waited for without an end; the lock of the bills gives up by itself and has a test of its own. */
    enum Change {
        PEOPLE_AND_FLATS("select id from society where id = '%s' for no key update", "wing") {
            @Override
            MockHttpServletRequestBuilder request(String name, String today) {
                return post("/api/v1/wings").content("{\"code\":\"" + name + "\"}");
            }
        },
        EXPENSES("select pg_advisory_xact_lock(hashtextextended('expense:%s', 0))", "expense") {
            @Override
            MockHttpServletRequestBuilder request(String name, String today) {
                return post("/api/v1/expenses").header("Idempotency-Key", UUID.randomUUID().toString()).content("{\"expenseDate\":\"" + today
                        + "\",\"category\":\"REPAIRS_MAINTENANCE\",\"vendor\":\"Sharma Electricals\",\"amount\":\"100.00\",\"description\":\"" + name + "\",\"paymentMode\":\"CASH\",\"fileIds\":[]}");
            }
        },
        NOTICES("select pg_advisory_xact_lock(hashtextextended('notice:%s', 0))", "notice") {
            @Override
            MockHttpServletRequestBuilder request(String name, String today) {
                return post("/api/v1/notices").header("Idempotency-Key", UUID.randomUUID().toString())
                        .content("{\"title\":\"Water supply " + name + "\",\"category\":\"GENERAL\",\"text\":\"No water\",\"fileIds\":[],\"publish\":false,\"urgent\":false,\"pinned\":false}");
            }
        },
        NOTIFICATION_SETTINGS("select pg_advisory_xact_lock(hashtextextended('notification-settings:%s', 0))", "society_notification_settings") {
            @Override
            MockHttpServletRequestBuilder request(String name, String today) {
                return put("/api/v1/notification-settings")
                        .content("{\"autoDuesReminders\":true,\"dueSoonDays\":3,\"overdueRepeatDays\":7,\"tenantsIncluded\":true,\"residentBillPayment\":true}");
            }
        };

        final String lock;
        final String table;

        Change(String lock, String table) {
            this.lock = lock;
            this.table = table;
        }

        abstract MockHttpServletRequestBuilder request(String name, String today);
    }

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired SocietyWaits waits;
    @Autowired SocietyService societies;
    @Autowired TransactionTemplate tx;
    @Autowired Clock clock;

    private final JdbcTemplate owner = OwnerJdbc.template();
    private final ExecutorService threads = Executors.newCachedThreadPool();
    private LoggedIn admin;
    private UUID society;

    @BeforeEach
    void aSociety() {
        admin = login.active(Set.of(Role.SOCIETY_ADMIN, Role.TREASURER));
        society = admin.society().getId();
    }

    @AfterEach
    void stop() {
        threads.shutdownNow();
    }

    private LoggedIn colleague() {
        return login.active(admin.society(), Set.of(Role.SOCIETY_ADMIN, Role.TREASURER));
    }

    private MockHttpServletResponse send(LoggedIn who, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("Authorization", who.bearer()).contentType(MediaType.APPLICATION_JSON)).andReturn().getResponse();
    }

    private MockHttpServletResponse change(LoggedIn who, Change change, String name) throws Exception {
        return send(who, change.request(name, BusinessTime.today(clock).toString()));
    }

    private MockHttpServletResponse bills(LoggedIn who) throws Exception {
        return send(who, put("/api/v1/opening-balances").content("{\"asOn\":\"" + BusinessTime.today(clock).minusDays(1) + "\",\"setupVersion\":null,\"rows\":[]}"));
    }

    private void untilWaiting(long n) throws InterruptedException {
        for (int i = 0; waits.waiting(society) != n; i++) {
            assertThat(i).as("%d wait, not %d", waits.waiting(society), n).isLessThan(3000);
            Thread.sleep(10);
        }
    }

    private int rows(Change change, UUID of) {
        return owner.queryForObject("select count(*) from " + change.table + " where society_id = ?", Integer.class, of);
    }

    private static void refused(MockHttpServletResponse r) throws Exception {
        assertThat(r.getStatus()).isEqualTo(429);
        String body = r.getContentAsString();
        assertThat((String) JsonPath.read(body, "$.code")).isEqualTo("RATE_LIMITED");
        assertThat((String) JsonPath.read(body, "$.limit")).isEqualTo("society-busy");
        assertThat((Integer) JsonPath.read(body, "$.retryAfterSeconds")).isEqualTo(2);
        assertThat((String) JsonPath.read(body, "$.detail")).isEqualTo("Other changes of your society are being saved right now. Nothing was changed. Please try again in a moment.");
    }

    @ParameterizedTest
    @EnumSource(Change.class)
    void threeWaitAndTheFourthIsRefusedAtOnce(Change change) throws Exception {
        LoggedIn other = login.active(Set.of(Role.SOCIETY_ADMIN, Role.TREASURER));
        LoggedIn fourth = colleague();
        List<Future<Integer>> three = new ArrayList<>();
        Future<?> command;
        try (Connection held = holding(change.lock.formatted(society))) {
            for (int i = 1; i <= 3; i++) {
                LoggedIn who = colleague();
                String name = "W" + i;
                three.add(threads.submit(() -> change(who, change, name).getStatus()));
            }
            untilWaiting(3);
            refused(change(fourth, change, "W4"));
            assertThat(rows(change, society)).as("nothing was changed").isZero();
            assertThat(change(other, change, "W1").getStatus()).as("another society").isBetween(200, 201);

            // an operator command or a job: no request, so it waits like before and takes no place
            command = threads.submit(() -> SocietyContext.runAs(society, () -> tx.execute(s -> {
                if (change == Change.PEOPLE_AND_FLATS) {
                    societies.lock(society);
                }
                return true;
            })));
            Thread.sleep(200);
            assertThat(command.isDone()).isEqualTo(change != Change.PEOPLE_AND_FLATS);
            assertThat(waits.waiting(society)).isEqualTo(3);
            held.rollback();
        }
        command.get(1, TimeUnit.MINUTES);
        List<Integer> answers = new ArrayList<>();
        for (Future<Integer> f : three) {
            answers.add(f.get(1, TimeUnit.MINUTES));
        }
        if (change == Change.NOTIFICATION_SETTINGS) { // one row for the society: the first save wins, the others have an old version
            assertThat(answers).containsExactlyInAnyOrder(200, 409, 409);
        } else {
            assertThat(answers).containsExactly(201, 201, 201);
            assertThat(change(fourth, change, "W4").getStatus()).as("the next press").isEqualTo(201);
            assertThat(rows(change, society)).isEqualTo(4);
        }
        assertThat(waits.waiting(society)).isZero();
    }

    /** One count for all locks of the society; the lock of the bills keeps its own answer. A lock that is free is taken without a place. */
    @Test
    void whoeverFindsThreeWaitingGetsTheAnswerOfHisScreen() throws Exception {
        try (Connection held = holding(Change.NOTICES.lock.formatted(society), "select pg_advisory_xact_lock(hashtextextended('billing:" + society + "', 0))")) {
            List<Future<Integer>> three = new ArrayList<>();
            for (int i = 1; i <= 3; i++) {
                LoggedIn who = colleague();
                three.add(threads.submit(() -> change(who, Change.NOTICES, "Water").getStatus()));
            }
            untilWaiting(3);
            MockHttpServletResponse busy = bills(admin);
            assertThat(busy.getStatus()).isEqualTo(409);
            assertThat((String) JsonPath.read(busy.getContentAsString(), "$.code")).isEqualTo("BILLING_BUSY");
            long from = System.nanoTime();
            MockHttpServletResponse setup = send(admin, put("/api/v1/billing-settings")
                    .content("{\"autoBilling\":false,\"firstBillingMonth\":null,\"billDay\":1,\"dueDays\":15,\"billNote\":null,\"version\":null}"));
            assertThat((String) JsonPath.read(setup.getContentAsString(), "$.code")).as("a change of the billing set-up waits in the same places (F-012.1 T-12b)").isEqualTo("BILLING_BUSY");
            assertThat((System.nanoTime() - from) / 1_000_000).as("ms; refused at once").isLessThan(2_000);
            assertThat(change(admin, Change.PEOPLE_AND_FLATS, "A").getStatus()).as("its lock is free").isEqualTo(201);
            assertThat(waits.waiting(society)).isEqualTo(3);
            held.rollback();
            for (Future<Integer> f : three) {
                assertThat(f.get(1, TimeUnit.MINUTES)).isEqualTo(201);
            }
        }
        assertThat(bills(admin).getStatus()).isEqualTo(200);
    }

    /** The lock of the bills counts too, while it is waited for. */
    @Test
    void aRequestThatWaitsForTheBillsHasAPlace() throws Exception {
        try (Connection held = holding("select pg_advisory_xact_lock(hashtextextended('billing:" + society + "', 0))")) {
            Future<Integer> waiting = threads.submit(() -> bills(admin).getStatus());
            untilWaiting(1);
            held.rollback();
            assertThat(waiting.get(1, TimeUnit.MINUTES)).isEqualTo(200);
        }
        assertThat(waits.waiting(society)).isZero();
    }

    /** F-012.1 I-4: a reversal waits for the lines of the bank statements before it has the lock of the bills, in one of the same places. Refused, it has changed nothing. */
    @Test
    void aReversalThatFindsThreeWaitingIsRefusedAtOnce() throws Exception {
        StatementsApi api = new StatementsApi(mvc);
        String flat = api.flat(admin, api.wing(admin, "A"), "1");
        String paid = StatementsApi.read(api.pay(admin, StatementsApi.form(flat, "500.00", "UPI", BusinessTime.today(clock), "PLACES00001", null, null, null, "Somebody", null)), "$.payment.id");
        String state = "select status || ' ' || version from payment where id = '" + paid + "'";
        String before = owner.queryForObject(state, String.class);
        LoggedIn colleague = colleague();
        try (Connection held = holding(Change.NOTICES.lock.formatted(society), lockOn("statement-lines:" + society))) {
            List<Future<Integer>> three = new ArrayList<>();
            for (int i = 1; i <= 3; i++) {
                LoggedIn who = colleague();
                three.add(threads.submit(() -> change(who, Change.NOTICES, "Water").getStatus()));
            }
            untilWaiting(3);
            refused(threads.submit(() -> reverse(colleague, paid)).get(10, TimeUnit.SECONDS));
            assertThat(owner.queryForObject(state, String.class)).isEqualTo(before).startsWith("RECORDED");
            held.rollback();
            for (Future<Integer> f : three) {
                assertThat(f.get(1, TimeUnit.MINUTES)).isEqualTo(201);
            }
        }
        assertThat(reverse(colleague, paid).getStatus()).as("the next press").isEqualTo(200);
        assertThat(waits.waiting(society)).isZero();
    }

    private MockHttpServletResponse reverse(LoggedIn who, String payment) throws Exception {
        return send(who, post("/api/v1/payments/" + payment + "/reverse").content("{\"kind\":\"ENTERED_BY_MISTAKE\",\"reason\":\"Typed for the wrong flat\",\"version\":0}"));
    }
}
