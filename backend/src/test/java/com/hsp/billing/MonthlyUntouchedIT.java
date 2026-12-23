package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.billing.service.BillingAutoRun.Outcome;
import com.hsp.billing.service.BillingAutoRunJob;
import com.hsp.common.security.Role;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** F-006 AC-2.7, 8.7: one-time bills change nothing of the monthly rules: first month, rate months, opening balances, automatic run, S-22. */
class MonthlyUntouchedIT extends OneTimeSupport {

    private static final YearMonth DEC = YearMonth.of(2026, 12);

    @Autowired BillingAutoRunJob job;

    /** A society where monthly billing was never set up (E-10), with one issued charge for its two flats. */
    private void onlyAOneTimeCharge(LocalDate day) throws Exception {
        admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        api = new PaymentsApi(mvc);
        useCharges();
        day(day);
        String wing = api.wing(admin, "MU");
        flats = new ArrayList<>(List.of(api.flat(admin, wing, "1"), api.flat(admin, wing, "2")));
        charges.issue(admin, ChargesApi.fixed("Lift repair", "1000.00", day.plusDays(15)));
        assertThat(count("bill")).isEqualTo(2);
    }

    private String settingsBody(boolean auto, String first, int billDay, Long version) {
        return "{\"autoBilling\":" + auto + ",\"firstBillingMonth\":" + BillingApi.q(first) + ",\"billDay\":" + billDay + ",\"dueDays\":15,\"billNote\":null,\"version\":" + version + "}";
    }

    @Test
    void theFirstBillingMonthCanBeSetAndChanged() throws Exception {
        onlyAOneTimeCharge(TODAY);
        api.get(admin, "/api/v1/billing-settings").andExpect(status().isOk()).andExpect(jsonPath("$.billsExist").value(false)).andExpect(jsonPath("$.firstOpenMonth").value("2026-12"));
        api.put(admin, "/api/v1/billing-settings", settingsBody(false, "2026-12", 1, null)).andExpect(status().isOk()).andExpect(jsonPath("$.billsExist").value(false));
        api.put(admin, "/api/v1/billing-settings", settingsBody(false, "2027-01", 1, 0L)).andExpect(status().isOk()).andExpect(jsonPath("$.firstBillingMonth").value("2027-01"));
    }

    @Test
    void aRateForTheMonthOfTheChargeIsNotRefused() throws Exception {
        onlyAOneTimeCharge(TODAY);
        api.put(admin, "/api/v1/billing-settings", settingsBody(false, "2026-11", 1, null)).andExpect(status().isOk());
        String head = api.head(admin, "Maintenance", "FIXED_PER_FLAT", "ALL_FLATS", 1, "500.00", null, null);
        assertThat(owner.queryForObject("select effective_from from charge_rate where charge_head_id = ?::uuid", LocalDate.class, head)).as("a new head starts in the first open month, not after the month of the charge")
                .isBeforeOrEqualTo(LocalDate.of(2026, 12, 1));
        day(LocalDate.of(2026, 12, 24));
        api.post(admin, "/api/v1/charge-heads/" + head + "/rates", "{\"effectiveFrom\":\"2027-01\",\"residentialRate\":\"600.00\",\"version\":" + api.headVersion(admin, head) + "}").andExpect(status().isCreated());
        run(DEC);
        assertThat(count("bill", "kind = 'MONTHLY'")).isEqualTo(2);
    }

    @Test
    void openingBalancesCanBeSaved() throws Exception {
        onlyAOneTimeCharge(TODAY);
        api.put(admin, "/api/v1/opening-balances", "{\"asOn\":\"2026-11-30\",\"setupVersion\":null,\"rows\":[{\"flatId\":\"" + flats.get(0) + "\",\"owes\":\"300.00\",\"advance\":null,\"version\":null}]}").andExpect(status().isOk());
        Br5Check.check(owner, account(flats.get(0)), flats.get(0), "opening dues beside a one-time bill");
    }

    @Test
    void theAutomaticRunOfTheMonthStillHappens() throws Exception {
        onlyAOneTimeCharge(LocalDate.of(2026, 12, 2));
        api.head(admin, "Maintenance", "FIXED_PER_FLAT", "ALL_FLATS", 1, "500.00", null, null);
        api.put(admin, "/api/v1/billing-settings", settingsBody(true, "2026-12", 5, null)).andExpect(status().isOk());
        assertThat(job.runOnce().get(societyId())).isEqualTo(Outcome.NOT_DUE);
        day(LocalDate.of(2026, 12, 5));
        assertThat(job.runOnce().get(societyId())).isEqualTo(Outcome.DONE);
        assertThat(count("bill", "kind = 'MONTHLY'")).isEqualTo(2);
        assertThat(job.runOnce().get(societyId())).isEqualTo(Outcome.ALREADY_RUN);
    }

    @Test
    void theBillRunsScreenDoesNotListACharge() throws Exception {
        onlyAOneTimeCharge(TODAY);
        api.get(admin, "/api/v1/bill-runs").andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(0));
        assertThat(count("bill_run")).isZero();
    }

    @Test
    void monthlyBillStillMade() throws Exception {
        society("MS", 2, "500.00", TODAY, DEC, OFF);
        useCharges();
        charges.issue(admin, ChargesApi.fixed("Lift repair", "1000.00", DUE, flats.get(0)));
        String preview = preview(DEC);
        assertThat(dec(preview, "$.flatsToBill")).isEqualByComparingTo("2");
        assertThat(dec(preview, "$.flatsAlreadyBilled")).isEqualByComparingTo("0");
        run(DEC);
        assertThat(count("bill", "kind = 'MONTHLY' and status = 'ISSUED'")).isEqualTo(2);
        charges.issue(admin, ChargesApi.fixed("Event", "100.00", DUE, flats.get(0)));
        assertThat(count("bill", "flat_id = '" + flats.get(0) + "'")).as("monthly and two one-time bills").isEqualTo(3);
        api.get(admin, "/api/v1/billing-settings").andExpect(jsonPath("$.firstOpenMonth").value("2027-01"));
    }
}
