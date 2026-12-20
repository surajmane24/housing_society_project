package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.billing.service.FinancialYear;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * F-005 AC-1.2 (B-039, F-004 BUG-1): each of the three failure codes that ChargeService can raise leaves NO bill, does not use a
 * number, and is listed as one FAILED run with its code. The three failures are provoked without mocks (design 9.1).
 */
class BillRunFailureIT extends AbstractIntegrationTest {

    static final String RUNS = "/api/v1/bill-runs";
    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    final JdbcTemplate jdbc = OwnerJdbc.template();

    private static YearMonth now() {
        return YearMonth.now(ZoneId.of("Asia/Kolkata"));
    }

    private static String fy() {
        return FinancialYear.of(LocalDate.now(ZoneId.of("Asia/Kolkata")));
    }

    private LoggedIn society(BillingApi api, String wingCode) throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String wing = api.wing(admin, wingCode);
        api.flat(admin, wing, "1");
        api.flat(admin, wing, "2");
        api.head(admin, "Maintenance", "FIXED_PER_FLAT", "ALL_FLATS", 1, "500.00", null, null);
        api.put(admin, "/api/v1/billing-settings", "{\"autoBilling\":false,\"firstBillingMonth\":\"" + now() + "\",\"billDay\":1,\"dueDays\":15,\"billNote\":null,\"version\":null}")
                .andExpect(status().isOk());
        return admin;
    }

    private void sequenceAt(UUID society, int last) {
        jdbc.update("delete from bill_sequence where society_id = ? and financial_year = ?", society, fy());
        jdbc.update("insert into bill_sequence (id, society_id, created_at, created_by, updated_at, updated_by, financial_year, last_number)"
                + " values (?, ?, now(), 'test', now(), 'test', ?, ?)", UUID.randomUUID(), society, fy(), last);
    }

    private int lastNumber(UUID society) {
        return jdbc.queryForObject("select last_number from bill_sequence where society_id = ? and financial_year = ?", Integer.class, society, fy());
    }

    private int bills(UUID society) {
        return jdbc.queryForObject("select count(*) from bill where society_id = ?", Integer.class, society);
    }

    private void oneFailedRun(BillingApi api, LoggedIn admin, String code, int otherRuns) throws Exception {
        UUID society = admin.society().getId();
        assertThat(jdbc.queryForObject("select count(*) from bill_run where society_id = ? and status = 'FAILED' and failure_code = ?", Integer.class, society, code)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from bill_run where society_id = ? and status <> 'FAILED'", Integer.class, society)).as("no run is DONE").isEqualTo(otherRuns);
        api.get(admin, RUNS + "?status=FAILED").andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].failureCode").value(code));
    }

    @Test
    void numberLimitReachedSavesNothingAndIsListed() throws Exception {
        BillingApi api = new BillingApi(mvc);
        LoggedIn admin = society(api, "FA");
        UUID society = admin.society().getId();
        sequenceAt(society, 999_999);
        api.post(admin, RUNS, "{\"month\":\"" + now() + "\"}").andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("BILL_RUN_FAILED"))
                .andExpect(jsonPath("$.failureCode").value("BILL_NUMBER_LIMIT"));
        assertThat(bills(society)).isZero();
        assertThat(lastNumber(society)).isEqualTo(999_999);
        oneFailedRun(api, admin, "BILL_NUMBER_LIMIT", 0);
    }

    @Test
    void aNumberTakenBehindOurBackIsAConcurrentChangeAndSavesNothing() throws Exception {
        BillingApi api = new BillingApi(mvc);
        LoggedIn admin = society(api, "FB");
        UUID society = admin.society().getId();
        sequenceAt(society, 0);
        // as the table owner: a bill with the next number (1) while the sequence is still behind
        BillingTestData.insertBill(jdbc, society, now().atDay(1), fy(), 1);
        assertThat(bills(society)).isEqualTo(1);
        api.post(admin, RUNS, "{\"month\":\"" + now() + "\"}").andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("BILL_RUN_FAILED"))
                .andExpect(jsonPath("$.failureCode").value("CONCURRENT_CHANGE"));
        assertThat(bills(society)).as("only the planted bill").isEqualTo(1);
        assertThat(lastNumber(society)).isZero();
        oneFailedRun(api, admin, "CONCURRENT_CHANGE", 1); // the one run of the planted bill
    }

    @Test
    void anErrorThatIsNotAnIntegrityErrorIsInternalErrorAndSavesNothing() throws Exception {
        BillingApi api = new BillingApi(mvc);
        LoggedIn admin = society(api, "FC");
        UUID society = admin.society().getId();
        sequenceAt(society, 0);
        String fn = "f005_boom_" + society.toString().replace('-', '_');
        jdbc.execute("create function " + fn + "() returns trigger language plpgsql as $$ begin raise exception 'boom for the test' using errcode = 'P0001'; end $$");
        jdbc.execute("create trigger " + fn + " before insert on bill for each row when (new.society_id = '" + society + "') execute function " + fn + "()");
        try {
            api.post(admin, RUNS, "{\"month\":\"" + now() + "\"}").andExpect(status().is5xxServerError());
        } finally {
            jdbc.execute("drop trigger if exists " + fn + " on bill");
            jdbc.execute("drop function if exists " + fn + "()");
        }
        assertThat(bills(society)).isZero();
        assertThat(lastNumber(society)).isZero();
        oneFailedRun(api, admin, "INTERNAL_ERROR", 0);
    }
}
