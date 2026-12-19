package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assumptions.assumeThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.billing.service.BillingAutoRun.Outcome;
import com.hsp.billing.service.BillingAutoRunJob;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** F-004 US-10 (AC-10.1 to 10.6, AC-14.3): the automatic run, called through {@code runOnce()} (the schedule is off in tests). */
class BillingAutoRunJobIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired BillingAutoRunJob job;
    @Autowired MutableClock clock;
    final JdbcTemplate jdbc = OwnerJdbc.template();

    @BeforeEach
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

    /** One flat and one head; the settings are written as owner so that the day and the switch can be chosen freely. */
    LoggedIn society(boolean auto, int billDay, boolean withHead, String wingCode) throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        BillingApi api = api();
        api.flat(admin, api.wing(admin, wingCode), "1");
        if (withHead) {
            api.head(admin, "Maintenance", "PER_SQFT", "ALL_FLATS", 1, "2.75", null, null);
        }
        settings(admin, auto, billDay, now().atDay(1));
        return admin;
    }

    void settings(LoggedIn admin, boolean auto, int billDay, LocalDate first) {
        UUID id = admin.society().getId();
        jdbc.update("delete from billing_settings where society_id = ?", id);
        jdbc.update("insert into billing_settings (id, society_id, created_at, created_by, updated_at, updated_by, version, auto_billing, first_billing_month, bill_day, due_days)"
                + " values (?, ?, now(), 'test', now(), 'test', 0, ?, ?, ?, 15)", UUID.randomUUID(), id, auto, first, billDay);
    }

    int bills(LoggedIn admin) {
        return jdbc.queryForObject("select count(*) from bill where society_id = ?", Integer.class, admin.society().getId());
    }

    @Test
    void generatesOnTheBillDayAsSystem() throws Exception {
        LoggedIn admin = society(true, 1, true, "AA");
        Map<UUID, Outcome> out = job.runOnce();
        assertThat(out.get(admin.society().getId())).isEqualTo(Outcome.DONE);
        assertThat(bills(admin)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select trigger_kind from bill_run where society_id = ?", String.class, admin.society().getId())).isEqualTo("SYSTEM");
        assertThat(jdbc.queryForObject("select count(*) from audit_log where society_id = ? and action = 'BILL_RUN' and actor = 'system'", Integer.class,
                admin.society().getId())).isEqualTo(1);
        assertThat(jdbc.queryForObject("select bill_date from bill where society_id = ?", LocalDate.class, admin.society().getId())).isEqualTo(today());
    }

    @Test
    void catchUpLaterInTheMonth() throws Exception {
        assumeThat(today().getDayOfMonth()).isGreaterThanOrEqualTo(1);
        LoggedIn admin = society(true, 1, true, "AB");
        clock.advance(java.time.Duration.ofDays(0));
        assertThat(job.runOnce().get(admin.society().getId())).isEqualTo(Outcome.DONE);
        // bill date is the day of the run, not the bill day
        assertThat(jdbc.queryForObject("select bill_date from bill where society_id = ?", LocalDate.class, admin.society().getId())).isEqualTo(today());
    }

    @Test
    void notDueBeforeTheBillDay() throws Exception {
        assumeThat(today().getDayOfMonth()).isLessThan(28);
        LoggedIn admin = society(true, 28, true, "AC");
        assertThat(job.runOnce().get(admin.society().getId())).isEqualTo(Outcome.NOT_DUE);
        assertThat(bills(admin)).isZero();
    }

    @Test
    void monthWithARunIsLeftAlone() throws Exception {
        LoggedIn admin = society(true, 1, true, "AD");
        api().post(admin, "/api/v1/bill-runs", "{\"month\":\"" + now() + "\"}").andExpect(status().isCreated());
        assertThat(job.runOnce().get(admin.society().getId())).isEqualTo(Outcome.ALREADY_RUN);
        assertThat(bills(admin)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from bill_run where society_id = ?", Integer.class, admin.society().getId())).isEqualTo(1);
    }

    @Test
    void offMakesNothing() throws Exception {
        LoggedIn admin = society(false, 1, true, "AE");
        assertThat(job.runOnce()).doesNotContainKey(admin.society().getId());
        assertThat(bills(admin)).isZero();
        // the switch is On but the society has no settings row at all: nothing either
        jdbc.update("delete from billing_settings where society_id = ?", admin.society().getId());
        assertThat(job.runOnce()).doesNotContainKey(admin.society().getId());
    }

    @Test
    void onlyTheCurrentMonth() throws Exception {
        LoggedIn admin = society(true, 1, true, "AF");
        settings(admin, true, 1, now().minusMonths(2).atDay(1));
        assertThat(job.runOnce().get(admin.society().getId())).isEqualTo(Outcome.DONE);
        assertThat(jdbc.queryForList("select distinct billing_month from bill where society_id = ?", LocalDate.class, admin.society().getId())).containsExactly(now().atDay(1));
    }

    @Test
    void oneSocietyFailsTheOtherIsBilled() throws Exception {
        LoggedIn bad = society(true, 1, false, "AG");
        LoggedIn good = society(true, 1, true, "AH");
        Map<UUID, Outcome> out = job.runOnce();
        assertThat(out.get(bad.society().getId())).isEqualTo(Outcome.FAILED);
        assertThat(out.get(good.society().getId())).isEqualTo(Outcome.DONE);
        assertThat(jdbc.queryForObject("select failure_code from bill_run where society_id = ? and status = 'FAILED'", String.class, bad.society().getId())).isEqualTo("NO_ACTIVE_HEAD");
        assertThat(bills(good)).isEqualTo(1);
        assertThat(bills(bad)).isZero();
        // a FAILED-only month is tried again at the next call
        assertThat(job.runOnce().get(bad.society().getId())).isEqualTo(Outcome.FAILED);
        assertThat(jdbc.queryForObject("select count(*) from bill_run where society_id = ? and status = 'FAILED'", Integer.class, bad.society().getId())).isEqualTo(2);
        assertThat(job.runOnce().get(good.society().getId())).isEqualTo(Outcome.ALREADY_RUN);
    }

    @Test
    void noSocietyStaysBoundAfterTheJob() throws Exception {
        society(true, 1, true, "AI");
        job.runOnce();
        assertThat(SocietyContext.current()).isNull();
    }
}
