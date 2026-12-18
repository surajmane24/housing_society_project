package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** F-004 US-6 (AC-6.1 to 6.3): rates from a month on. */
class ChargeRateIT extends AbstractIntegrationTest {

    static final String HEADS = "/api/v1/charge-heads";
    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    final JdbcTemplate jdbc = OwnerJdbc.template();

    static YearMonth now() {
        return YearMonth.now(ZoneId.of("Asia/Kolkata"));
    }

    String newRate(BillingApi api, LoggedIn admin, String head, YearMonth from, String res) throws Exception {
        long v = api.headVersion(admin, head);
        api.post(admin, HEADS + "/" + head + "/rates", "{\"effectiveFrom\":\"" + from + "\",\"residentialRate\":\"" + res + "\",\"version\":" + v + "}")
                .andExpect(status().isCreated());
        List<String> ids = BillingApi.readAny(api.get(admin, HEADS + "/" + head), "$.rates[?(@.effectiveFrom=='" + from + "')].id");
        return ids.get(0);
    }

    @Test
    void historyAndRateOfAMonth() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        BillingApi api = new BillingApi(mvc);
        String head = api.head(admin, "Maintenance", "PER_SQFT", "ALL_FLATS", 1, "2.75", null, null);
        newRate(api, admin, head, now().plusMonths(1), "3.00");
        newRate(api, admin, head, now().plusMonths(3), "3.25");
        api.get(admin, HEADS + "/" + head).andExpect(jsonPath("$.rates.length()").value(3)).andExpect(jsonPath("$.rates[0].residentialRate").value("3.25"))
                .andExpect(jsonPath("$.rates[2].residentialRate").value("2.75")).andExpect(jsonPath("$.currentRate.residentialRate").value("2.75"))
                .andExpect(jsonPath("$.nextRate.residentialRate").value("3.00")).andExpect(jsonPath("$.rates[0].removable").value(true));
        // the same month again, and a rate that breaks the method rule
        long v = api.headVersion(admin, head);
        api.post(admin, HEADS + "/" + head + "/rates", "{\"effectiveFrom\":\"" + now().plusMonths(1) + "\",\"residentialRate\":\"4.00\",\"version\":" + v + "}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DUPLICATE_VALUE")).andExpect(jsonPath("$.fieldErrors[0].field").value("effectiveFrom"));
        api.post(admin, HEADS + "/" + head + "/rates", "{\"effectiveFrom\":\"" + now().plusMonths(5) + "\",\"unitRate\":\"4.00\",\"version\":" + v + "}")
                .andExpect(status().isBadRequest());
        api.post(admin, HEADS + "/" + head + "/rates", "{\"effectiveFrom\":\"" + now().plusMonths(30) + "\",\"residentialRate\":\"4.00\",\"version\":" + v + "}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("effectiveFrom"));
    }

    @Test
    void rateForABilledMonthIsRefused() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        BillingApi api = new BillingApi(mvc);
        String head = api.head(admin, "Maintenance", "PER_SQFT", "ALL_FLATS", 1, "2.75", null, null);
        BillingTestData.insertBill(jdbc, admin.society().getId(), now().atDay(1), "2026-27", 1, UUID.fromString(head));
        long v = api.headVersion(admin, head);
        api.post(admin, HEADS + "/" + head + "/rates", "{\"effectiveFrom\":\"" + now() + "\",\"residentialRate\":\"3.00\",\"version\":" + v + "}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("RATE_MONTH_HAS_BILLS")).andExpect(jsonPath("$.billedUpTo").value(now().toString()))
                .andExpect(jsonPath("$.firstOpenMonth").value(now().plusMonths(1).toString()));
        newRate(api, admin, head, now().plusMonths(1), "3.00");
        // the first rate is on a billed month: it cannot be removed
        List<String> ids = BillingApi.readAny(api.get(admin, HEADS + "/" + head), "$.rates[?(@.effectiveFrom=='" + now() + "')].id");
        api.delete(admin, HEADS + "/" + head + "/rates/" + ids.get(0) + "?version=" + api.headVersion(admin, head)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RATE_MONTH_HAS_BILLS"));
    }

    @Test
    void removeScheduledRateAndNotTheLastOne() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        BillingApi api = new BillingApi(mvc);
        String head = api.head(admin, "Maintenance", "PER_SQFT", "ALL_FLATS", 1, "2.75", null, null);
        String scheduled = newRate(api, admin, head, now().plusMonths(2), "3.00");
        api.delete(admin, HEADS + "/" + head + "/rates/" + scheduled + "?version=" + api.headVersion(admin, head)).andExpect(status().isOk())
                .andExpect(jsonPath("$.rates.length()").value(1)).andExpect(jsonPath("$.nextRate").value((Object) null))
                .andExpect(jsonPath("$.currentRate.residentialRate").value("2.75"));
        assertThat(jdbc.queryForObject("select count(*) from audit_log where society_id = ? and action = 'CHARGE_RATE_REMOVED'", Integer.class, admin.society().getId())).isEqualTo(1);
        List<String> only = BillingApi.readAny(api.get(admin, HEADS + "/" + head), "$.rates[*].id");
        api.delete(admin, HEADS + "/" + head + "/rates/" + only.get(0) + "?version=" + api.headVersion(admin, head)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LAST_RATE"));
        api.delete(admin, HEADS + "/" + head + "/rates/" + UUID.randomUUID() + "?version=" + api.headVersion(admin, head)).andExpect(status().isNotFound());
    }
}
