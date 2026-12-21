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
import com.hsp.notification.NotificationTestSupport;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.YearMonth;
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
 * F-010 AC-1.6 (T-E2): a bill run of 2,000 flats (2,000 owners, 400 tenants) with its BILL_ISSUED requests. (1) The requests cost at most
 * 20 % of the run: the hook is timed again on the same data, in its own transaction, and compared with the rest of the run. (2) Every
 * Recipient's inbox item exists within 1 minute of the commit. (3) Every Delivery has left Queued within 15 minutes. The times are
 * written to the log and to the dev notes.
 */
class NotificationTimingIT extends AbstractIntegrationTest {

    private static final Logger log = LoggerFactory.getLogger(NotificationTimingIT.class);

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
    void twoThousandFlatsBillRunWithNotifications() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        BillingTimingIT.insertSociety(jdbc, society, 6_200_000_000L);
        BillingApi api = new BillingApi(mvc);
        api.head(admin, "Maintenance", "FIXED_PER_FLAT", "ALL_FLATS", 1, "3000.00", "3000.00", null); // shops too
        YearMonth month = BillRunIT.now();
        api.put(admin, "/api/v1/billing-settings", "{\"autoBilling\":false,\"firstBillingMonth\":\"" + month + "\",\"billDay\":1,\"dueDays\":15,\"billNote\":null,\"version\":null}")
                .andExpect(status().isOk());

        long t0 = System.nanoTime();
        String run = api.post(admin, "/api/v1/bill-runs", "{\"month\":\"" + month + "\"}").andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long runMs = (System.nanoTime() - t0) / 1_000_000;
        UUID runId = UUID.fromString(JsonPath.read(run, "$.id"));
        assertThat(count("select count(*) from notification_request where society_id = ? and type = 'BILL_ISSUED'", society)).isEqualTo(2000);

        // (1) the hook alone, on the same data: delete its requests and make them again in a transaction of their own
        LocalDate due = jdbc.queryForObject("select due_date from bill where bill_run_id = ? limit 1", LocalDate.class, runId);
        jdbc.update("delete from notification_request where society_id = ? and type = 'BILL_ISSUED'", society);
        long t1 = System.nanoTime();
        SocietyContext.runAs(society, () -> tx.execute(s -> {
            hooks.billsIssued(runId, month, due);
            return null;
        }));
        long hookMs = (System.nanoTime() - t1) / 1_000_000;
        assertThat(count("select count(*) from notification_request where society_id = ? and type = 'BILL_ISSUED'", society)).isEqualTo(2000);

        // (2) the inbox: expansion of all 2,000 requests
        long t2 = System.nanoTime();
        nts.expandOnly(society);
        long inboxMs = (System.nanoTime() - t2) / 1_000_000;
        assertThat(count("select count(*) from inbox_item where society_id = ? and type = 'BILL_ISSUED'", society)).isEqualTo(2400);

        // (3) the Deliveries: send until none is Queued, at most 15 minutes
        long t3 = System.nanoTime();
        int queued = count("select count(*) from delivery where society_id = ? and status = 'QUEUED'", society);
        int queuedAtStart = queued;
        while (queued > 0 && System.nanoTime() - t3 < 15L * 60 * 1_000_000_000) {
            nts.sendOnly(society);
            queued = count("select count(*) from delivery where society_id = ? and status = 'QUEUED'", society);
        }
        long sendMs = (System.nanoTime() - t3) / 1_000_000;

        String line = String.format("NotificationTimingIT: 2000 flats, run %d ms (hook %d ms = %.1f %% of the rest), inbox %d ms for 2400 items, %d Deliveries left Queued in %d ms",
                runMs, hookMs, 100.0 * hookMs / Math.max(1, runMs - hookMs), inboxMs, queuedAtStart, sendMs);
        log.info(line);
        System.out.println(line);
        assertThat(queuedAtStart).as("every Recipient has a push Delivery in the test set-up").isPositive();
        assertThat(hookMs).as("the requests add at most 20 % to the run (AC-1.6)").isLessThanOrEqualTo((runMs - hookMs) / 5);
        assertThat(inboxMs).as("inbox within 1 minute (AC-1.6)").isLessThan(60_000);
        assertThat(queued).as("every Delivery left Queued within 15 minutes (AC-1.6)").isZero();
    }
}
