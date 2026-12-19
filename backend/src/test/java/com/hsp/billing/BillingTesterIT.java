package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.billing.service.BillingAutoRun.Outcome;
import com.hsp.billing.service.BillingAutoRunJob;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * F-004 tester additions: the sub-cases the developer marked partly covered (AC-6.4, 9.5, 9.6, 10.2) and the races of design 10.5.
 * Uses only the public API, the job's {@code runOnce()} and the test clock.
 */
class BillingTesterIT extends AbstractIntegrationTest {

    static final String RUNS = "/api/v1/bill-runs";
    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired BillingAutoRunJob job;
    @Autowired MutableClock clock;
    final JdbcTemplate jdbc = OwnerJdbc.template();

    @BeforeEach
    @AfterEach
    void resetClock() {
        clock.reset();
    }

    static YearMonth now() {
        return YearMonth.now(ZoneId.of("Asia/Kolkata"));
    }

    static LocalDate today() {
        return LocalDate.now(ZoneId.of("Asia/Kolkata"));
    }

    BillingApi api() {
        return new BillingApi(mvc);
    }

    void settings(LoggedIn admin, boolean auto, int billDay) {
        UUID id = admin.society().getId();
        jdbc.update("delete from billing_settings where society_id = ?", id);
        jdbc.update("insert into billing_settings (id, society_id, created_at, created_by, updated_at, updated_by, version, auto_billing, first_billing_month, bill_day, due_days)"
                + " values (?, ?, now(), 'test', now(), 'test', 0, ?, ?, ?, 15)", UUID.randomUUID(), id, auto, now().atDay(1), billDay);
    }

    /** One flat of the default area and the 2.75 maintenance head; returns the admin. */
    LoggedIn society(String wingCode, boolean auto, int billDay) throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        BillingApi api = api();
        api.flat(admin, api.wing(admin, wingCode), "1");
        api.head(admin, "Maintenance", "PER_SQFT", "ALL_FLATS", 1, "2.75", null, null);
        settings(admin, auto, billDay);
        return admin;
    }

    /** Days from today (India) to the given day of the month after this one. */
    static long daysToDayOfNextMonth(int day) {
        return java.time.temporal.ChronoUnit.DAYS.between(today(), now().plusMonths(1).atDay(day));
    }

    // AC-6.4: a scheduled rate is used by the run of its month (the clock is moved into that month)
    @Test
    void aScheduledRateIsUsedWhenItsMonthComes() throws Exception {
        LoggedIn admin = society("TA", true, 1);
        BillingApi api = api();
        String head = jdbc.queryForObject("select id::text from charge_head where society_id = ?", String.class, admin.society().getId());
        long v = api.headVersion(admin, head);
        api.post(admin, "/api/v1/charge-heads/" + head + "/rates", "{\"effectiveFrom\":\"" + now().plusMonths(1) + "\",\"residentialRate\":\"4.00\",\"version\":" + v + "}")
                .andExpect(status().isCreated());
        // the current month still uses 2.75 (preview, as the admin)
        api.get(admin, RUNS + "/preview?month=" + now()).andExpect(status().isOk()).andExpect(jsonPath("$.flats[0].lines[0].rate").value("2.75"));
        // move the clock to the 5th of next month: the automatic run bills that month with the scheduled rate
        clock.advance(Duration.ofDays(daysToDayOfNextMonth(5)));
        assertThat(job.runOnce().get(admin.society().getId())).isEqualTo(Outcome.DONE);
        BigDecimal area = jdbc.queryForObject("select area from bill where society_id = ?", BigDecimal.class, admin.society().getId());
        BigDecimal total = jdbc.queryForObject("select total from bill where society_id = ?", BigDecimal.class, admin.society().getId());
        assertThat(total).isEqualByComparingTo(area.multiply(new BigDecimal("4.00")));
        assertThat(jdbc.queryForObject("select to_char(billing_month,'YYYY-MM') from bill where society_id = ?", String.class, admin.society().getId()))
                .isEqualTo(now().plusMonths(1).toString());
    }

    // AC-10.2: a fixed day of the month. Bill day 10: the 9th is not due; the 15th is a catch-up with bill date = the 15th
    @Test
    void catchUpOnAFixedDayOfTheMonth() throws Exception {
        LoggedIn admin = society("TB", true, 10);
        clock.advance(Duration.ofDays(daysToDayOfNextMonth(9)));
        assertThat(job.runOnce().get(admin.society().getId())).isEqualTo(Outcome.NOT_DUE);
        assertThat(jdbc.queryForObject("select count(*) from bill where society_id = ?", Integer.class, admin.society().getId())).isZero();
        clock.advance(Duration.ofDays(6));
        assertThat(job.runOnce().get(admin.society().getId())).isEqualTo(Outcome.DONE);
        assertThat(jdbc.queryForObject("select bill_date from bill where society_id = ?", LocalDate.class, admin.society().getId())).isEqualTo(now().plusMonths(1).atDay(15));
        // a second check on the same day makes nothing new
        assertThat(job.runOnce().get(admin.society().getId())).isEqualTo(Outcome.ALREADY_RUN);
        assertThat(jdbc.queryForObject("select count(*) from bill where society_id = ?", Integer.class, admin.society().getId())).isEqualTo(1);
    }

    // AC-9.5 / BR-19: two manual runs at the same moment, ten rounds, each in a new society
    @Test
    void twoManualRunsAtOnceTenRounds() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 1; round <= 10; round++) {
                LoggedIn admin = society("C" + round, false, 1);
                BillingApi api = api();
                api.flat(admin, api.wing(admin, "D" + round), "1");
                api.flat(admin, api.wing(admin, "E" + round), "1");
                CountDownLatch go = new CountDownLatch(1);
                Callable<Integer> call = () -> {
                    go.await();
                    return api.post(admin, RUNS, "{\"month\":\"" + now() + "\"}").andReturn().getResponse().getStatus();
                };
                Future<Integer> a = pool.submit(call);
                Future<Integer> b = pool.submit(call);
                go.countDown();
                List<Integer> codes = List.of(a.get(), b.get());
                assertThat(codes).as("round %d", round).allMatch(c -> c == 201 || c == 409);
                assertThat(codes).as("round %d", round).contains(201);
                UUID soc = admin.society().getId();
                assertThat(jdbc.queryForObject("select count(*) from bill where society_id = ? and status = 'ISSUED'", Integer.class, soc)).as("round %d live bills", round).isEqualTo(3);
                assertThat(jdbc.queryForObject("select count(distinct flat_id) from bill where society_id = ?", Integer.class, soc)).as("round %d flats", round).isEqualTo(3);
                assertThat(jdbc.queryForList("select number_in_year from bill where society_id = ? order by 1", Integer.class, soc)).as("round %d numbers", round).containsExactly(1, 2, 3);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    // AC-9.5, user against the automatic run, ten rounds
    @Test
    void aManualRunAgainstTheAutomaticRunTenRounds() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 1; round <= 10; round++) {
                LoggedIn admin = society("F" + round, true, 1);
                BillingApi api = api();
                api.flat(admin, api.wing(admin, "G" + round), "1");
                CountDownLatch go = new CountDownLatch(1);
                Future<Integer> manual = pool.submit(() -> {
                    go.await();
                    return api.post(admin, RUNS, "{\"month\":\"" + now() + "\"}").andReturn().getResponse().getStatus();
                });
                Future<Object> auto = pool.submit(() -> {
                    go.await();
                    return job.runOnce();
                });
                go.countDown();
                int code = manual.get();
                auto.get();
                assertThat(code).as("round %d", round).isIn(201, 409);
                UUID soc = admin.society().getId();
                assertThat(jdbc.queryForObject("select count(*) from bill where society_id = ? and status = 'ISSUED'", Integer.class, soc)).as("round %d", round).isEqualTo(2);
                assertThat(jdbc.queryForList("select number_in_year from bill where society_id = ? order by 1", Integer.class, soc)).as("round %d numbers", round).containsExactly(1, 2);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    // AC-9.6: a failed run uses no number and "can be run again"
    @Test
    void afterAFailedRunTheSameMonthCanBeRunAgainFromNumberOne() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        BillingApi api = api();
        api.flat(admin, api.wing(admin, "TF"), "1");
        List<String> heads = new java.util.ArrayList<>();
        for (int i = 1; i <= 11; i++) {
            heads.add(api.head(admin, "Huge " + i, "FIXED_PER_FLAT", "ALL_FLATS", i, "1000000.00", null, null));
        }
        settings(admin, false, 1);
        api.post(admin, RUNS, "{\"month\":\"" + now() + "\"}").andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.failureCode").value("TOTAL_TOO_LARGE"));
        UUID soc = admin.society().getId();
        assertThat(jdbc.queryForObject("select count(*) from bill where society_id = ?", Integer.class, soc)).isZero();
        // the failed run does not consume a number
        assertThat(jdbc.queryForObject("select coalesce(max(last_number),0) from bill_sequence where society_id = ?", Integer.class, soc)).isZero();
        for (String h : heads.subList(1, heads.size())) {
            api.post(admin, "/api/v1/charge-heads/" + h + "/deactivate", "{\"version\":" + api.headVersion(admin, h) + "}").andExpect(status().isOk());
        }
        api.post(admin, RUNS, "{\"month\":\"" + now() + "\"}").andExpect(status().isCreated()).andExpect(jsonPath("$.billsMade").value(1)).andExpect(jsonPath("$.status").value("DONE"));
        assertThat(jdbc.queryForList("select number_in_year from bill where society_id = ?", Integer.class, soc)).containsExactly(1);
        api.get(admin, RUNS + "?size=10").andExpect(jsonPath("$.totalItems").value(2));
    }
}
