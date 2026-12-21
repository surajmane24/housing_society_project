package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** F-005 US-12 (AC-12.1 to 12.5, 7.7, 11.12): waive the whole late fee of a bill; the bill row never changes. */
class LateFeeWaiverIT extends TimeTravelSupport {

    static final YearMonth DEC = YearMonth.of(2026, 12);
    static final YearMonth JAN = YearMonth.of(2027, 1);
    static final YearMonth FEB = YearMonth.of(2027, 2);

    /** One flat; December on 1-Dec, January on 1-Jan (late fee 18.92 for December); the clock stands on 1-Jan. */
    void decAndJan(String wing) throws Exception {
        society(wing, 1, "3837.50", LocalDate.of(2026, 11, 30), DEC, interest("12.00", 0));
        day(LocalDate.of(2026, 12, 1));
        run(DEC);
        day(LocalDate.of(2027, 1, 1));
        run(JAN);
    }

    String waive(String billId, String reason) throws Exception {
        return api.post(admin, "/api/v1/bills/" + billId + "/waive-late-fee", "{\"reason\":\"" + reason + "\"}").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    Map<String, Object> billRow(String billId) {
        return owner.queryForMap("select total, late_fee_total, late_fee_method, late_fee_rate, status, version, updated_at, updated_by from bill where id = ?::uuid", billId);
    }

    @Test
    void waiveLeavesTheBillRowAsItWas() throws Exception {
        decAndJan("WA");
        String flat = flats.get(0);
        String janId = billId(flat, JAN);
        Map<String, Object> before = billRow(janId);
        day(LocalDate.of(2027, 1, 3));
        String after = waive(janId, "Committee decision");
        assertThat(JsonPath.<String>read(after, "$.lateFeeWaiver.amount")).isEqualTo("18.92");
        assertThat(JsonPath.<String>read(after, "$.lateFeeWaiver.reason")).isEqualTo("Committee decision");
        assertThat(JsonPath.<String>read(after, "$.lateFeeWaiver.waivedByName")).isNotBlank();
        assertThat(dec(after, "$.total")).isEqualByComparingTo("3856.42");
        assertThat(JsonPath.<Boolean>read(after, "$.settlement.lateFeeWaived")).isTrue();
        assertThat(dec(after, "$.settlement.outstanding")).isEqualByComparingTo("3837.50");
        assertThat(billRow(janId)).isEqualTo(before); // trap 2: not a single column of the bill changed
        assertThat(owner.queryForObject("select count(*) from late_fee_waiver where bill_id = ?::uuid", Integer.class, janId)).isEqualTo(1);
        assertThat(owner.queryForObject("select count(*) from audit_log where action = 'LATE_FEE_WAIVED' and society_id = ?", Integer.class, admin.society().getId())).isEqualTo(1);
        String account = account(flat);
        assertThat(dec(account, "$.totalDues")).isEqualByComparingTo("7675.00");
        // reading the bill again shows the same
        assertThat(JsonPath.<String>read(bill(flat, JAN), "$.lateFeeWaiver.amount")).isEqualTo("18.92");
    }

    @Test
    void paidPartIsUsedAgain() throws Exception {
        decAndJan("WB");
        String flat = flats.get(0);
        day(LocalDate.of(2027, 1, 5));
        pay(flat, "7694.92", "UPI0000041"); // December 3,837.50 + January 3,837.50 + late fee 18.92 = 7,693.92; one rupee goes to advance
        String a1 = account(flat);
        assertThat(dec(a1, "$.totalDues")).isEqualByComparingTo("0.00");
        assertThat(dec(a1, "$.advance")).isEqualByComparingTo("1.00");
        waive(billId(flat, JAN), "Water pipe burst in the building");
        String a2 = account(flat);
        assertThat(dec(a2, "$.totalDues")).isEqualByComparingTo("0.00");
        assertThat(dec(a2, "$.advance")).isEqualByComparingTo("19.92"); // the 18.92 that paid the late fee is free again
        assertThat(owner.queryForObject("select count(*) from money_allocation where release_reason = 'LATE_FEE_WAIVED' and society_id = ?", Integer.class, admin.society().getId())).isGreaterThan(0);
        new LedgerSupport(null, null, null, null, null, owner).checkBalanceRule(java.util.UUID.fromString(flat));
    }

    @Test
    void refused() throws Exception {
        decAndJan("WC");
        String flat = flats.get(0);
        String dec = billId(flat, DEC);
        String jan = billId(flat, JAN);
        api.post(admin, "/api/v1/bills/" + dec + "/waive-late-fee", "{\"reason\":\"No fee here\"}").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NO_LATE_FEE"));
        waive(jan, "First time");
        api.post(admin, "/api/v1/bills/" + jan + "/waive-late-fee", "{\"reason\":\"Second time\"}").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("LATE_FEE_ALREADY_WAIVED"));
        // a cancelled bill with a late fee
        day(LocalDate.of(2027, 2, 1));
        run(FEB);
        String feb = billId(flat, FEB);
        long version = ((Number) JsonPath.read(bill(flat, FEB), "$.version")).longValue();
        api.post(admin, "/api/v1/bills/" + feb + "/cancel", "{\"reason\":\"Made in error\",\"version\":" + version + "}").andExpect(status().isOk());
        api.post(admin, "/api/v1/bills/" + feb + "/waive-late-fee", "{\"reason\":\"Too late\"}").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("BILL_ALREADY_CANCELLED"));
        // reason rules and the permission
        api.post(admin, "/api/v1/bills/" + jan + "/waive-late-fee", "{\"reason\":\"abc\"}").andExpect(status().isBadRequest());
        api.post(admin, "/api/v1/bills/" + java.util.UUID.randomUUID() + "/waive-late-fee", "{\"reason\":\"Does not exist\"}").andExpect(status().isNotFound());
        var owner1 = login.active(admin.society(), Set.of(Role.OWNER));
        api.post(owner1, "/api/v1/bills/" + jan + "/waive-late-fee", "{\"reason\":\"Not allowed\"}").andExpect(status().isForbidden());
    }

    @Test
    void daysNotChargedAgain() throws Exception {
        decAndJan("WD");
        String flat = flats.get(0);
        waive(billId(flat, JAN), "Committee decision");
        day(LocalDate.of(2027, 2, 1));
        run(FEB);
        String feb = bill(flat, FEB);
        // December: 46 days = 58.04, of which 18.92 was charged (and waived) on the January bill: 39.12 now; January: 15 days = 18.92
        assertThat(dec(feb, "$.lines[1].amount")).isEqualByComparingTo("58.04");
        assertThat(dec(feb, "$.lateFeeItems[0].amount")).isEqualByComparingTo("39.12");
    }

    @Test
    void hintForABackdatedPayment() throws Exception {
        decAndJan("WE");
        String flat = flats.get(0);
        day(LocalDate.of(2027, 1, 3));
        // January's 3,837.50 first? No: the oldest due is December. A payment dated 10-Dec for December's bill stops 15 days charged on the January bill
        String result = payOn(flat, "3837.50", "UPI0000051", LocalDate.of(2026, 12, 10));
        assertThat(JsonPath.<Integer>read(result, "$.lateFeeHints.length()")).isEqualTo(1);
        assertThat(JsonPath.<String>read(result, "$.lateFeeHints[0].billNumber")).isEqualTo(JsonPath.<String>read(bill(flat, JAN), "$.billNumber"));
        assertThat(JsonPath.<String>read(result, "$.lateFeeHints[0].billId")).isEqualTo(billId(flat, JAN));
        assertThat(new java.math.BigDecimal(JsonPath.read(result, "$.lateFeeHints[0].amount").toString())).isEqualByComparingTo("18.92");
        // a payment dated after the days that were counted gives no hint
        String later = payOn(flat, "100.00", "UPI0000052", LocalDate.of(2027, 1, 3));
        assertThat(JsonPath.<Integer>read(later, "$.lateFeeHints.length()")).isZero();
        // once waived there is no hint either
        decAndJanAgain();
    }

    private void decAndJanAgain() throws Exception {
        String flat = flats.get(0);
        waive(billId(flat, JAN), "Committee decision");
        String third = payOn(flat, "100.00", "UPI0000053", LocalDate.of(2026, 12, 11));
        assertThat(JsonPath.<Integer>read(third, "$.lateFeeHints.length()")).isZero();
    }

    @Test
    void cancelAndGenerateAgain() throws Exception {
        decAndJan("WF");
        String flat = flats.get(0);
        String jan = billId(flat, JAN);
        long version = ((Number) JsonPath.read(bill(flat, JAN), "$.version")).longValue();
        api.post(admin, "/api/v1/bills/" + jan + "/cancel", "{\"reason\":\"Rate was wrong\",\"version\":" + version + "}").andExpect(status().isOk());
        run(JAN);
        String again = bill(flat, JAN);
        assertThat(JsonPath.<String>read(again, "$.status")).isEqualTo("ISSUED");
        assertThat(dec(again, "$.lines[1].amount")).isEqualByComparingTo("18.92"); // the days are charged again: the cancelled bill holds nothing
        assertThat(dec(again, "$.total")).isEqualByComparingTo("3856.42");
        // a late fee that was waived on a cancelled bill is charged again on the new one
        String id2 = billId(flat, JAN);
        waive(id2, "Committee decision");
        long v2 = ((Number) JsonPath.read(bill(flat, JAN), "$.version")).longValue();
        api.post(admin, "/api/v1/bills/" + id2 + "/cancel", "{\"reason\":\"Rate was wrong again\",\"version\":" + v2 + "}").andExpect(status().isOk());
        run(JAN);
        assertThat(dec(bill(flat, JAN), "$.lines[1].amount")).isEqualByComparingTo("18.92");
        assertThat(JsonPath.<Object>read(bill(flat, JAN), "$.lateFeeWaiver")).isNull();
    }

    @Test
    void lateFeesElsewhere() throws Exception {
        decAndJan("WG");
        String flat = flats.get(0);
        String dec = bill(flat, DEC);
        List<Map<String, Object>> elsewhere = JsonPath.read(dec, "$.lateFeesElsewhere");
        assertThat(elsewhere).hasSize(1);
        assertThat(elsewhere.get(0).get("billNumber")).isEqualTo(JsonPath.<String>read(bill(flat, JAN), "$.billNumber"));
        assertThat(elsewhere.get(0).get("amount").toString()).isEqualTo("18.92");
        assertThat(elsewhere.get(0).get("billId")).isEqualTo(billId(flat, JAN));
        // the January bill holds its own fee: nothing is elsewhere for it
        assertThat(JsonPath.<Integer>read(bill(flat, JAN), "$.lateFeesElsewhere.length()")).isZero();
    }
}
