package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;

/** F-006 AC-3.1 to 3.3, 8.8: a one-time bill in the dues, the flat account and payments, with the numbers of the requirements. */
class OneTimeDuesIT extends OneTimeSupport {

    private static final YearMonth DEC = YearMonth.of(2026, 12);

    private String number(String billId) {
        return owner.queryForObject("select bill_number from bill where id = ?::uuid", String.class, billId);
    }

    private String details(String billId) throws Exception {
        return api.get(admin, "/api/v1/bills/" + billId).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    @Test
    void opensDue() throws Exception {
        society("DA", 2, "500.00", TODAY, DEC, OFF);
        useCharges();
        String flat = flats.get(0);
        String bill = oneTimeBill(charges.issueId(admin, ChargesApi.fixed("Lift repair", "1000.00", DUE, flat)), flat);
        String account = account(flat);
        assertThat(dec(account, "$.totalDues")).isEqualByComparingTo("1000.00");
        assertThat(dec(account, "$.overdueAmount")).isEqualByComparingTo("0.00");
        assertThat(outstanding(account, number(bill))).isEqualByComparingTo("1000.00");
        assertThat((String) JsonPath.read(account, "$.dues[0].dueDate")).isEqualTo("2027-01-07");
        api.get(admin, "/api/v1/dues").andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].flatLabel").value("DA-1")).andExpect(jsonPath("$.items[0].totalDues").value("1000.00"));
        api.post(admin, "/api/v1/payments/preview", "{\"flatId\":\"" + flat + "\",\"amount\":\"400.00\"}").andExpect(status().isOk()).andExpect(jsonPath("$..billNumber").value(org.hamcrest.Matchers.hasItem(number(bill))));
        assertThat((String) JsonPath.read(details(bill), "$.settlement.paymentStatus")).isEqualTo("UNPAID");
        pay(flat, "400.00", "UPI0000DA01");
        assertThat((String) JsonPath.read(details(bill), "$.settlement.paymentStatus")).isEqualTo("PARTLY_PAID");
        assertThat(dec(details(bill), "$.settlement.outstanding")).isEqualByComparingTo("600.00");
        pay(flat, "600.00", "UPI0000DA02");
        assertThat((String) JsonPath.read(details(bill), "$.settlement.paymentStatus")).isEqualTo("PAID");
        assertThat(dec(account(flat), "$.totalDues")).isEqualByComparingTo("0.00");
    }

    @Test
    void overdueFromDayAfter() throws Exception {
        society("DB", 1, "500.00", TODAY, DEC, OFF);
        useCharges();
        String flat = flats.get(0);
        String bill = oneTimeBill(charges.issueId(admin, ChargesApi.fixed("Lift repair", "1000.00", DUE)), flat);
        day(DUE);
        assertThat((Boolean) JsonPath.read(details(bill), "$.settlement.overdue")).as("on the due date").isFalse();
        assertThat(dec(account(flat), "$.overdueAmount")).isEqualByComparingTo("0.00");
        day(DUE.plusDays(1));
        assertThat((Boolean) JsonPath.read(details(bill), "$.settlement.overdue")).as("the day after").isTrue();
        assertThat(dec(account(flat), "$.overdueAmount")).isEqualByComparingTo("1000.00");
        api.get(admin, "/api/v1/dues?overdueOnly=true").andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].daysOverdue").value(1));
    }

    /** AC-3.2: advance 1,662.50, one-time bill 1,000.00: Paid at once, advance 662.50, the total stays 1,000.00. */
    @Test
    void advancePaysBill() throws Exception {
        society("DC", 1, "500.00", TODAY, DEC, OFF);
        useCharges();
        String flat = flats.get(0);
        pay(flat, "1662.50", "UPI0000DC01");
        String charge = charges.issue(admin, ChargesApi.fixed("Lift repair", "1000.00", DUE));
        assertThat(dec(charge, "$.outstanding")).isEqualByComparingTo("0.00");
        assertThat(dec(charge, "$.liveTotal")).isEqualByComparingTo("1000.00");
        String bill = details(oneTimeBill(JsonPath.read(charge, "$.id"), flat));
        assertThat((String) JsonPath.read(bill, "$.settlement.paymentStatus")).isEqualTo("PAID");
        assertThat(dec(bill, "$.total")).isEqualByComparingTo("1000.00");
        assertThat(dec(account(flat), "$.advance")).isEqualByComparingTo("662.50");
        Br5Check.check(owner, account(flat), flat, "advance used");
    }

    /** AC-3.3: December 3,837.50 due 16-Dec and a one-time bill 1,000.00 due 05-Jan; 4,000.00 settles December and gives 162.50 to the charge. */
    @Test
    void allocationOrder() throws Exception {
        society("DD", 1, "3837.50", LocalDate.of(2026, 11, 30), DEC, OFF);
        useCharges();
        String flat = flats.get(0);
        day(LocalDate.of(2026, 12, 1));
        run(DEC);
        String monthly = billId(flat, DEC);
        day(LocalDate.of(2026, 12, 21));
        String oneTime = oneTimeBill(charges.issueId(admin, ChargesApi.fixed("Lift repair", "1000.00", LocalDate.of(2027, 1, 5))), flat);
        String earlier = oneTimeBill(charges.issueId(admin, ChargesApi.fixed("Same day, later due date", "50.00", LocalDate.of(2027, 1, 6))), flat);
        pay(flat, "4000.00", "UPI0000DD01");
        assertThat((String) JsonPath.read(details(monthly), "$.settlement.paymentStatus")).isEqualTo("PAID");
        assertThat((String) JsonPath.read(details(oneTime), "$.settlement.paymentStatus")).isEqualTo("PARTLY_PAID");
        assertThat(dec(details(oneTime), "$.settlement.outstanding")).isEqualByComparingTo("837.50");
        assertThat((String) JsonPath.read(details(earlier), "$.settlement.paymentStatus")).isEqualTo("UNPAID");
        Br5Check.check(owner, account(flat), flat, "allocation");
    }

    @Test
    void flatWithOneTimeBillNotDeleted() throws Exception {
        society("DE", 2, "500.00", TODAY, DEC, OFF);
        useCharges();
        String flat = flats.get(0);
        String bill = oneTimeBill(charges.issueId(admin, ChargesApi.fixed("Lift repair", "1000.00", DUE, flat)), flat);
        refusedToDelete(flat);
        api.post(admin, "/api/v1/bills/" + bill + "/cancel", "{\"reason\":\"Wrong flat chosen\",\"version\":0}").andExpect(status().isOk());
        refusedToDelete(flat);
        api.delete(admin, "/api/v1/flats/" + flats.get(1) + "?version=" + api.flatVersion(admin, flats.get(1))).andExpect(status().isNoContent());
    }

    private void refusedToDelete(String flat) throws Exception {
        api.delete(admin, "/api/v1/flats/" + flat + "?version=" + api.flatVersion(admin, flat)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("FLAT_HAS_BILLING_HISTORY"));
    }
}
