package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.billing.service.BillingNotifications;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.notification.NotificationTestSupport;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * TESTER (F-010 slice E round, AC-1.6 as written): "a bill run for 2,000 flats (about 6,000 Recipients of BILL_ISSUED)". The developer's
 * {@code NotificationTimingIT} has 2,400 Recipients (2,000 owners, 400 tenants). This class adds two joint owners to 1,800 flats, so the
 * same run has exactly 6,000 Recipients, and measures the same three limits the same way: hook at most 20 % of the run, every Inbox item
 * within 1 minute, every Delivery out of Queued within 15 minutes. Run it with nothing else on the machine.
 */
class NotificationTimingTesterIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired NotificationTestSupport nts;
    @Autowired BillingNotifications hooks;
    @Autowired TransactionTemplate tx;
    final JdbcTemplate jdbc = OwnerJdbc.template();

    private int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    @Test
    void twoThousandFlatsWithSixThousandRecipients() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        BillingTimingIT.insertSociety(jdbc, society, 6_500_000_000L);
        addJointOwners(society, 6_600_000_000L);

        BillingApi api = new BillingApi(mvc);
        api.head(admin, "Maintenance", "FIXED_PER_FLAT", "ALL_FLATS", 1, "3000.00", "3000.00", null);
        YearMonth month = BillRunIT.now();
        api.put(admin, "/api/v1/billing-settings", "{\"autoBilling\":false,\"firstBillingMonth\":\"" + month + "\",\"billDay\":1,\"dueDays\":15,\"billNote\":null,\"version\":null}")
                .andExpect(status().isOk());

        long t0 = System.nanoTime();
        String run = api.post(admin, "/api/v1/bill-runs", "{\"month\":\"" + month + "\"}").andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long runMs = (System.nanoTime() - t0) / 1_000_000;
        UUID runId = UUID.fromString(JsonPath.read(run, "$.id"));

        LocalDate due = jdbc.queryForObject("select due_date from bill where bill_run_id = ? limit 1", LocalDate.class, runId);
        jdbc.update("delete from notification_request where society_id = ? and type = 'BILL_ISSUED'", society);
        long t1 = System.nanoTime();
        SocietyContext.runAs(society, () -> tx.execute(s -> {
            hooks.billsIssued(runId, month, due);
            return null;
        }));
        long hookMs = (System.nanoTime() - t1) / 1_000_000;

        long t2 = System.nanoTime();
        nts.expandOnly(society);
        long inboxMs = (System.nanoTime() - t2) / 1_000_000;
        int items = count("select count(*) from inbox_item where society_id = ? and type = 'BILL_ISSUED'", society);

        long t3 = System.nanoTime();
        int queued = count("select count(*) from delivery where society_id = ? and status = 'QUEUED'", society);
        int queuedAtStart = queued;
        while (queued > 0 && System.nanoTime() - t3 < 15L * 60 * 1_000_000_000) {
            nts.sendOnly(society);
            queued = count("select count(*) from delivery where society_id = ? and status = 'QUEUED'", society);
        }
        long sendMs = (System.nanoTime() - t3) / 1_000_000;
        String line = String.format("NotificationTimingTesterIT: 2000 flats, run %d ms (hook %d ms = %.1f %% of the rest), inbox %d ms for %d items, %d Deliveries left Queued in %d ms",
                runMs, hookMs, 100.0 * hookMs / Math.max(1, runMs - hookMs), inboxMs, items, queuedAtStart, sendMs);
        System.out.println(line);
        assertThat(items).isEqualTo(6000);
        assertThat(hookMs).as("the requests add at most 20 % to the run (AC-1.6)").isLessThanOrEqualTo((runMs - hookMs) / 5);
        assertThat(queued).as("every Delivery left Queued within 15 minutes (AC-1.6)").isZero();
        assertThat(inboxMs).as("inbox within 1 minute for about 6,000 Recipients (AC-1.6)").isLessThan(60_000);
    }

    /** Two joint owners on 1,800 flats, so the society has 6,000 Recipients instead of 2,400. */
    private void addJointOwners(UUID society, long firstMobile) {
        String audit = "created_at, created_by, updated_at, updated_by";
        String now = "now(), 'test', now(), 'test'";
        // two joint owners on each of the first 1,800 flats (by number): 2,000 + 400 + 3,600 = 6,000 Recipients
        java.util.List<UUID> joint = jdbc.queryForList("select id from flat where society_id = ? and number::int <= 1800", UUID.class, society);
        java.util.List<Object[]> persons = new java.util.ArrayList<>();
        java.util.List<Object[]> members = new java.util.ArrayList<>();
        java.util.List<Object[]> links = new java.util.ArrayList<>();
        long mobile = firstMobile;
        for (UUID flat : joint) {
            for (int j = 0; j < 2; j++) {
                UUID person = UUID.randomUUID();
                UUID member = UUID.randomUUID();
                persons.add(new Object[] {person, "Joint " + j, "+91" + mobile, TestPeople.emailOf("+91" + mobile++)});
                members.add(new Object[] {member, society, person});
                links.add(new Object[] {UUID.randomUUID(), society, flat, member});
            }
        }
        OwnerJdbc.together(jdbc, () -> {
            jdbc.batchUpdate("insert into person (id, " + audit + ", name, mobile, email) values (?, " + now + ", ?, ?, ?)", persons);
            jdbc.batchUpdate("insert into society_member (id, society_id, " + audit + ", person_id, roles, status, invited_at, roles_follow_links) values (?, ?, " + now
                    + ", ?, ARRAY['OWNER']::varchar[], 'ACTIVE', now(), true)", members);
        });
        jdbc.batchUpdate("insert into flat_link (id, society_id, " + audit + ", flat_id, member_id, relation, household, is_primary, moved_in_on) values (?, ?, " + now
                + ", ?, ?, 'OWNER', 'OWNER', false, date '2020-01-01')", links);
    }

    /**
     * F-006 AC-7.7 and 2.8 as written: a one-time charge for 2,000 flats with 6,000 Recipients ({@code OneTimeTimingIT} has 2,400): the requests cost at
     * most 20 % of the rest of the issue, the issue stays within 60 seconds, every Inbox item within 1 minute.
     */
    @Test
    void oneTimeChargeWithSixThousandRecipients() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        BillingTimingIT.insertSociety(jdbc, society, 7_100_000_000L);
        addJointOwners(society, 7_200_000_000L);
        ChargesApi api = new ChargesApi(mvc);
        LocalDate due = LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")).plusDays(15);
        String form = ChargesApi.fixed("Lift repair contribution", "10000.00", due);
        String token = api.token(admin, form);
        long t0 = System.nanoTime();
        String charge = PaymentsApi.read(api.issue(admin, UUID.randomUUID().toString(), form, token).andExpect(status().isCreated()), "$.id");
        long issueMs = (System.nanoTime() - t0) / 1_000_000;

        jdbc.update("delete from notification_request where society_id = ? and type = 'CHARGE_ISSUED'", society);
        long t1 = System.nanoTime();
        SocietyContext.runAs(society, () -> tx.execute(s -> {
            hooks.chargeIssued(UUID.fromString(charge), "Lift repair contribution", due);
            return null;
        }));
        long hookMs = (System.nanoTime() - t1) / 1_000_000;

        long t2 = System.nanoTime();
        nts.expandOnly(society);
        long inboxMs = (System.nanoTime() - t2) / 1_000_000;
        int items = count("select count(*) from inbox_item where society_id = ? and type = 'CHARGE_ISSUED'", society);
        System.out.println(String.format("NotificationTimingTesterIT: one-time charge, 2000 flats, issue %d ms (hook %d ms = %.1f %% of the rest), inbox %d ms for %d items",
                issueMs, hookMs, 100.0 * hookMs / Math.max(1, issueMs - hookMs), inboxMs, items));
        assertThat(items).isEqualTo(6000);
        assertThat(issueMs).as("issue within 60 s (AC-2.8)").isLessThan(60_000);
        assertThat(hookMs).as("the requests add at most 20 % to the issue (AC-7.7)").isLessThanOrEqualTo((issueMs - hookMs) / 5);
        assertThat(inboxMs).as("inbox within 1 minute for about 6,000 Recipients (AC-7.7)").isLessThan(60_000);
    }
}
