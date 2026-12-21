package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.billing.entity.Bill;
import com.hsp.billing.service.BillCancellationPolicy;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** F-004 US-11 (AC-11.1 to 11.5): cancel one bill or a month; a policy bean can refuse. */
@Import(BillCancelIT.PolicyConfig.class)
class BillCancelIT extends AbstractIntegrationTest {

    static final AtomicBoolean REFUSE = new AtomicBoolean();
    static final java.util.concurrent.atomic.AtomicInteger LAST_SIZE = new java.util.concurrent.atomic.AtomicInteger();

    @TestConfiguration
    static class PolicyConfig {
        @Bean
        BillCancellationPolicy testPolicy() {
            return (List<Bill> bills) -> {
                LAST_SIZE.set(bills.size());
                if (REFUSE.get()) {
                    throw new HspException(ErrorCode.BILL_HAS_PAYMENT, "has payment");
                }
            };
        }
    }

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    final JdbcTemplate jdbc = OwnerJdbc.template();

    @AfterEach
    void reset() {
        REFUSE.set(false);
    }

    record S(LoggedIn admin, BillingApi api) {}

    S society() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        BillingApi api = new BillingApi(mvc);
        String wing = api.wing(admin, "CN");
        api.flat(admin, wing, "1");
        api.flat(admin, wing, "2");
        api.head(admin, "Maintenance", "PER_SQFT", "ALL_FLATS", 1, "2.75", null, null);
        BillsApiSupport.settings(api, admin);
        BillsApiSupport.generate(api, admin);
        return new S(admin, api);
    }

    List<String> ids(S s) {
        return jdbc.queryForList("select id::text from bill where society_id = ? order by number_in_year", String.class, s.admin().society().getId());
    }

    int audit(S s, String bulk) {
        return jdbc.queryForObject("select count(*) from audit_log where society_id = ? and action = 'BILL_CANCELLED' and detail::text like ?", Integer.class,
                s.admin().society().getId(), "%\"bulk\": " + bulk + "%");
    }

    @Test
    void cancelOneKeepsTheNumberAndRegenerateGivesANewOne() throws Exception {
        S s = society();
        String id = ids(s).get(0);
        s.api().post(s.admin(), "/api/v1/bills/" + id + "/cancel", "{\"reason\":\"Wrong owner name\",\"version\":0}").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelReason").value("Wrong owner name")).andExpect(jsonPath("$.billNumber").isNotEmpty());
        assertThat(jdbc.queryForObject("select cancelled_by_member_id from bill where id = ?::uuid", String.class, id)).isEqualTo(s.admin().member().getId().toString());
        assertThat(audit(s, "false")).isEqualTo(1);
        s.api().post(s.admin(), "/api/v1/bill-runs", "{\"month\":\"" + BillsApiSupport.now() + "\"}").andExpect(status().isCreated()).andExpect(jsonPath("$.billsMade").value(1))
                .andExpect(jsonPath("$.flatsAlreadyBilled").value(1));
        assertThat(jdbc.queryForList("select number_in_year from bill where society_id = ? order by 1", Integer.class, s.admin().society().getId())).containsExactly(1, 2, 3);
    }

    @Test
    void cancelledCannotBeCancelledAgainAndNothingChangesABill() throws Exception {
        S s = society();
        String id = ids(s).get(0);
        s.api().post(s.admin(), "/api/v1/bills/" + id + "/cancel", "{\"reason\":\"Wrong owner name\",\"version\":0}").andExpect(status().isOk());
        s.api().post(s.admin(), "/api/v1/bills/" + id + "/cancel", "{\"reason\":\"Wrong owner name\",\"version\":1}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BILL_ALREADY_CANCELLED"));
        s.api().put(s.admin(), "/api/v1/bills/" + id, "{}").andExpect(status().is4xxClientError());
        s.api().delete(s.admin(), "/api/v1/bills/" + id).andExpect(status().is4xxClientError());
        s.api().post(s.admin(), "/api/v1/bills/" + ids(s).get(1) + "/cancel", "{\"reason\":\"abc\",\"version\":0}").andExpect(status().isBadRequest());
        s.api().post(s.admin(), "/api/v1/bills/" + ids(s).get(1) + "/cancel", "{\"reason\":\"Wrong owner name\",\"version\":7}").andExpect(status().isConflict());
    }

    @Test
    void cancelMonthNeedsTheTypedMonth() throws Exception {
        S s = society();
        String m = BillsApiSupport.now().toString();
        s.api().post(s.admin(), "/api/v1/bills/cancel-month", "{\"month\":\"" + m + "\",\"confirmMonth\":\"" + BillsApiSupport.now().minusMonths(1) + "\",\"reason\":\"Rates were wrong\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("confirmMonth"));
        assertThat(jdbc.queryForObject("select count(*) from bill where society_id = ? and status = 'ISSUED'", Integer.class, s.admin().society().getId())).isEqualTo(2);
        s.api().post(s.admin(), "/api/v1/bills/cancel-month", "{\"month\":\"" + m + "\",\"confirmMonth\":\"" + m + "\",\"reason\":\"Rates were wrong\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.cancelled").value(2)).andExpect(jsonPath("$.month").value(m));
        assertThat(jdbc.queryForObject("select count(*) from bill where society_id = ? and status = 'ISSUED'", Integer.class, s.admin().society().getId())).isZero();
        assertThat(audit(s, "true")).isEqualTo(2);
        s.api().post(s.admin(), "/api/v1/bills/cancel-month", "{\"month\":\"" + m + "\",\"confirmMonth\":\"" + m + "\",\"reason\":\"Rates were wrong\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.cancelled").value(0));
    }

    @Test
    void policyRefusal() throws Exception {
        S s = society();
        REFUSE.set(true);
        String m = BillsApiSupport.now().toString();
        s.api().post(s.admin(), "/api/v1/bills/" + ids(s).get(0) + "/cancel", "{\"reason\":\"Wrong owner name\",\"version\":0}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BILL_HAS_PAYMENT"));
        s.api().post(s.admin(), "/api/v1/bills/cancel-month", "{\"month\":\"" + m + "\",\"confirmMonth\":\"" + m + "\",\"reason\":\"Rates were wrong\"}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BILL_HAS_PAYMENT"));
        assertThat(LAST_SIZE.get()).as("the month is checked in ONE call with all bills").isEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from bill where society_id = ? and status = 'ISSUED'", Integer.class, s.admin().society().getId())).isEqualTo(2);
    }
}
