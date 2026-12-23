package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;

/** F-006 AC-3.5, 3.6 (Q5): the late fee of an unpaid one-time bill is charged on the next monthly bill, by the rule of the day it was issued. */
class OneTimeLateFeeIT extends OneTimeSupport {

    private static final YearMonth FEB = YearMonth.of(2027, 2);
    private static final YearMonth MAR = YearMonth.of(2027, 3);

    /** One flat, late fee as given, first billing month February; the charge of 10,000.00 is due on 07-Jan-2027. Returns its bill id. */
    private String chargedInDecember(String wing, String lateFee) throws Exception {
        society(wing, 1, "500.00", TODAY, FEB, lateFee);
        useCharges();
        return oneTimeBill(charges.issueId(admin, ChargesApi.fixed("Lift repair", "10000.00", DUE)), flats.get(0));
    }

    private String february() throws Exception {
        day(LocalDate.of(2027, 2, 1));
        run(FEB);
        return bill(flats.get(0), FEB);
    }

    private String number(String billId) {
        return owner.queryForObject("select bill_number from bill where id = ?::uuid", String.class, billId);
    }

    /** 10,000.00 at 12 % for 24 days (08 to 31 Jan): 78.904… = 78.90. */
    @Test
    void chargedOnNextMonthlyBill() throws Exception {
        String oneTime = chargedInDecember("LA", interest("12.00", 0));
        api.get(admin, "/api/v1/bills/" + oneTime).andExpect(jsonPath("$.lateFeeRule.method").value("SIMPLE_INTEREST")).andExpect(jsonPath("$.lateFeeRule.rate").value("12.00")).andExpect(jsonPath("$.lines.length()").value(1));
        String feb = february();
        assertThat((String) JsonPath.read(feb, "$.lines[1].headName")).isEqualTo("Late fee");
        assertThat(dec(feb, "$.lines[1].amount")).isEqualByComparingTo("78.90");
        assertThat(dec(feb, "$.total")).isEqualByComparingTo("578.90");
        assertThat((Integer) JsonPath.read(feb, "$.lateFeeItems.length()")).isEqualTo(1);
        assertThat((String) JsonPath.read(feb, "$.lateFeeItems[0].billNumber")).isEqualTo(number(oneTime));
        assertThat((Integer) JsonPath.read(feb, "$.lateFeeItems[0].days")).isEqualTo(24);
        // the one-time bill itself is not changed (AC-3.6)
        api.get(admin, "/api/v1/bills/" + oneTime).andExpect(jsonPath("$.total").value("10000.00")).andExpect(jsonPath("$.lines.length()").value(1));
        // March: 52 days = 170.958… less the 78.90 charged before = 92.06, and the February bill's own late fee
        day(LocalDate.of(2027, 3, 1));
        run(MAR);
        String mar = bill(flats.get(0), MAR);
        assertThat((String) JsonPath.read(mar, "$.lateFeeItems[0].billNumber")).isEqualTo(number(oneTime));
        assertThat(dec(mar, "$.lateFeeItems[0].amount")).isEqualByComparingTo("92.06");
        Br5Check.check(owner, account(flats.get(0)), flats.get(0), "late fee of a one-time bill");
    }

    @Test
    void aFixedLateFeeIsChargedOnce() throws Exception {
        chargedInDecember("LB", fixed("100.00", 5));
        assertThat(dec(february(), "$.lines[1].amount")).isEqualByComparingTo("100.00");
    }

    /** Off on the day of the charge: no late fee for that bill, also when it is switched on afterwards. */
    @Test
    void noRuleWhenOff() throws Exception {
        String oneTime = chargedInDecember("LC", OFF);
        api.get(admin, "/api/v1/bills/" + oneTime).andExpect(jsonPath("$.lateFeeRule").value((Object) null));
        settings(FEB, interest("12.00", 0), null);
        assertThat((Integer) JsonPath.read(february(), "$.lines.length()")).isEqualTo(1);
    }

    /** E-10: no settings row at all: the charge works and carries no rule. */
    @Test
    void noRuleWithoutSettings() throws Exception {
        society("LD", 1, "500.00", TODAY, FEB, interest("12.00", 0));
        useCharges();
        owner.update("delete from billing_settings where society_id = ?", societyId());
        String bill = oneTimeBill(charges.issueId(admin, ChargesApi.fixed("Lift repair", "100.00", DUE)), flats.get(0));
        api.get(admin, "/api/v1/bills/" + bill).andExpect(jsonPath("$.lateFeeRule").value((Object) null)).andExpect(jsonPath("$.note").value((Object) null));
    }

    @Test
    void waiverOnHolder() throws Exception {
        String oneTime = chargedInDecember("LE", interest("12.00", 0));
        String feb = JsonPath.read(february(), "$.id");
        api.post(admin, "/api/v1/bills/" + oneTime + "/waive-late-fee", "{\"reason\":\"Committee decision\"}").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NO_LATE_FEE"));
        api.post(admin, "/api/v1/bills/" + feb + "/waive-late-fee", "{\"reason\":\"Committee decision\"}").andExpect(status().isOk()).andExpect(jsonPath("$.lateFeeWaiver.amount").value("78.90"));
        assertThat(dec(account(flats.get(0)), "$.totalDues")).as("10,000.00 and the charges of February").isEqualByComparingTo("10500.00");
        Br5Check.check(owner, account(flats.get(0)), flats.get(0), "waiver");
    }
}
