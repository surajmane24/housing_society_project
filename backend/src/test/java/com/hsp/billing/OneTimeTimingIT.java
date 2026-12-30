package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.billing.service.BillingNotifications;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.notification.NotificationTestSupport;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * F-006 AC-1.7, 2.8: a one-time charge for all 2,000 flats (2,000 owners, 400 tenants) is previewed within 30 seconds and issued within 60
 * seconds, notifications included. The times are written to the log and to the dev notes.
 */
class OneTimeTimingIT extends AbstractIntegrationTest {

    private static final Logger log = LoggerFactory.getLogger(OneTimeTimingIT.class);

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired NotificationTestSupport nts;
    @Autowired BillingNotifications hooks;
    @Autowired TransactionTemplate tx;
    final JdbcTemplate jdbc = OwnerJdbc.template();

    /** preview and issue */
    @Test
    void twoThousandFlatsPreviewIn30SecondsAndIssueIn60() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        BillingTimingIT.insertSociety(jdbc, society, 6_700_000_000L);
        ChargesApi api = new ChargesApi(mvc);
        String form = ChargesApi.form("Lift repair contribution", "REPAIRS", "As decided in the SGM", "PER_SQFT", "\"20.00\"", "ALL_FLATS", List.of(), LocalDate.now(ZoneId.of("Asia/Kolkata")).plusDays(15));

        long t0 = System.nanoTime();
        String preview = api.preview(admin, form).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long previewMs = (System.nanoTime() - t0) / 1_000_000;
        assertThat((int) JsonPath.read(preview, "$.flatCount")).isEqualTo(2000);

        long t1 = System.nanoTime();
        api.issue(admin, UUID.randomUUID().toString(), form, JsonPath.read(preview, "$.previewToken")).andExpect(status().isCreated());
        long issueMs = (System.nanoTime() - t1) / 1_000_000;

        String line = String.format("OneTimeTimingIT: 2000 flats, preview %d ms, issue %d ms", previewMs, issueMs);
        log.info(line);
        System.out.println(line);
        assertThat(jdbc.queryForObject("select count(*) from bill where society_id = ? and kind = 'ONE_TIME'", Integer.class, society)).isEqualTo(2000);
        assertThat(jdbc.queryForObject("select max(number_in_year) from bill where society_id = ?", Integer.class, society)).isEqualTo(2000);
        assertThat(previewMs).as("preview within 30 s (AC-1.7)").isLessThan(30_000);
        assertThat(issueMs).as("issue within 60 s (AC-2.8)").isLessThan(60_000);
    }

    /** AC-7.7: the requests cost at most 20 % of the issue (the hook timed again alone on the same bills, the middle of three) and every Inbox item exists within 1 minute. */
    @Test
    void issueWithNotifications() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        BillingTimingIT.insertSociety(jdbc, society, 6_800_000_000L);
        ChargesApi api = new ChargesApi(mvc);
        LocalDate due = LocalDate.now(ZoneId.of("Asia/Kolkata")).plusDays(15);
        String form = ChargesApi.fixed("Lift repair contribution", "10000.00", due);
        String token = api.token(admin, form);
        long t0 = System.nanoTime();
        String charge = PaymentsApi.read(api.issue(admin, UUID.randomUUID().toString(), form, token).andExpect(status().isCreated()), "$.id");
        long issueMs = (System.nanoTime() - t0) / 1_000_000;
        String mine = "select count(*) from notification_request where society_id = ? and type = 'CHARGE_ISSUED'";
        assertThat(jdbc.queryForObject(mine, Integer.class, society)).isEqualTo(2000);

        // three times, and the middle one counts: one pause of the machine is as long as the whole hook (0.25 s) and says nothing about it
        List<Long> hookTimes = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            jdbc.update("delete from notification_request where society_id = ? and type = 'CHARGE_ISSUED'", society);
            long t1 = System.nanoTime();
            SocietyContext.runAs(society, () -> tx.execute(s -> {
                hooks.chargeIssued(UUID.fromString(charge), "Lift repair contribution", due);
                return null;
            }));
            hookTimes.add((System.nanoTime() - t1) / 1_000_000);
            assertThat(jdbc.queryForObject(mine, Integer.class, society)).isEqualTo(2000);
        }
        long hookMs = hookTimes.stream().sorted().toList().get(1);

        long t2 = System.nanoTime();
        nts.expandOnly(society);
        long inboxMs = (System.nanoTime() - t2) / 1_000_000;
        String line = String.format("OneTimeTimingIT: 2000 flats, issue %d ms (hook %s, middle %d ms = %.1f %% of the rest), inbox %d ms for 2400 items", issueMs, hookTimes, hookMs, 100.0 * hookMs / Math.max(1, issueMs - hookMs), inboxMs);
        log.info(line);
        System.out.println(line);
        assertThat(jdbc.queryForObject("select count(*) from inbox_item where society_id = ? and type = 'CHARGE_ISSUED'", Integer.class, society)).isEqualTo(2400);
        assertThat(issueMs).as("issue within 60 s (AC-2.8)").isLessThan(60_000);
        assertThat(hookMs).as("the requests add at most 20 % to the issue (AC-7.7)").isLessThanOrEqualTo((issueMs - hookMs) / 5);
        assertThat(inboxMs).as("inbox within 1 minute (AC-7.7)").isLessThan(60_000);
    }
}
