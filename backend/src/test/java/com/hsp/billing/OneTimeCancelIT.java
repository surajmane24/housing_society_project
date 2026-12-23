package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** F-006 US-5: cancel one bill of a charge, or the whole charge. */
class OneTimeCancelIT extends OneTimeSupport {

    private static final YearMonth DEC = YearMonth.of(2026, 12);
    private static final YearMonth FEB = YearMonth.of(2027, 2);

    private ResultActions cancelBill(String bill) throws Exception {
        return api.post(admin, "/api/v1/bills/" + bill + "/cancel", "{\"reason\":\"Wrong flat chosen\",\"version\":0}");
    }

    private ResultActions cancelCharge(String charge, Object typed) throws Exception {
        return api.post(admin, ChargesApi.URL + "/" + charge + "/cancel", "{\"reason\":\" Issued by mistake \",\"confirmLiveBills\":" + typed + "}");
    }

    private String billStatus(String bill) {
        return owner.queryForObject("select status from bill where id = ?::uuid", String.class, bill);
    }

    private String charge(String title, String amount, String... on) throws Exception {
        return charges.issueId(admin, ChargesApi.fixed(title, amount, DUE, on));
    }

    private void world(String wing, int flatCount) throws Exception {
        society(wing, flatCount, "500.00", TODAY, FEB, interest("12.00", 0));
        useCharges();
    }

    private void balances() throws Exception {
        for (String f : flats) {
            Br5Check.check(owner, account(f), f, "after cancel");
        }
    }

    @Test
    void cancelOneBill() throws Exception {
        world("CA", 2);
        String charge = charge("Lift repair", "1000.00");
        String bill = oneTimeBill(charge, flats.get(0));
        String number = owner.queryForObject("select bill_number from bill where id = ?::uuid", String.class, bill);
        api.post(admin, "/api/v1/bills/" + bill + "/cancel", "{\"reason\":\"abc\",\"version\":0}").andExpect(status().isBadRequest());
        cancelBill(bill).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED")).andExpect(jsonPath("$.billNumber").value(number)).andExpect(jsonPath("$.cancelReason").value("Wrong flat chosen"))
                .andExpect(jsonPath("$.cancelledByName").isNotEmpty()).andExpect(jsonPath("$.cancelledAt").isNotEmpty());
        assertThat(count("flat_due", "bill_id = '" + bill + "' and voided_at is not null")).as("its due is closed").isEqualTo(1);
        assertThat(dec(account(flats.get(0)), "$.totalDues")).isEqualByComparingTo("0.00");
        assertThat(dec(account(flats.get(1)), "$.totalDues")).isEqualByComparingTo("1000.00");
        balances();
    }

    @Test
    void paidDirectlyRefused() throws Exception {
        world("CB", 1);
        String bill = oneTimeBill(charge("Lift repair", "1000.00"), flats.get(0));
        String payment = pay(flats.get(0), "400.00", "UPI0000CB01");
        String number = owner.queryForObject("select bill_number from bill where id = ?::uuid", String.class, bill);
        cancelBill(bill).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("BILL_HAS_PAYMENT")).andExpect(jsonPath("$.billNumber").value(number));
        assertThat(billStatus(bill)).isEqualTo("ISSUED");
        reverse(payment); // the payment is no longer live
        cancelBill(bill).andExpect(status().isOk());
        balances();
    }

    /** AC-5.2: settled only from an advance: cancelled, and the money goes to the next open bill, the rest is advance again. */
    @Test
    void paidFromAdvanceAllowed() throws Exception {
        world("CC", 1);
        String flat = flats.get(0);
        pay(flat, "1662.50", "UPI0000CC01");
        String first = oneTimeBill(charge("Lift repair", "1000.00"), flat);
        String second = oneTimeBill(charge("Painting", "1000.00"), flat);
        assertThat(dec(account(flat), "$.totalDues")).isEqualByComparingTo("337.50");
        cancelBill(first).andExpect(status().isOk());
        api.get(admin, "/api/v1/bills/" + second).andExpect(jsonPath("$.settlement.paymentStatus").value("PAID"));
        assertThat(dec(account(flat), "$.advance")).isEqualByComparingTo("662.50");
        balances();
    }

    @Test
    void cancelWholeCharge() throws Exception {
        world("CD", 3);
        String charge = charge("Lift repair", "1000.00");
        pay(flats.get(2), "50.00", "UPI0000CD01"); // goes to the bill of flat 3 …
        cancelCharge(charge, 3).andExpect(status().isConflict()); // … so the charge cannot be cancelled (AC-5.4)
        reverse(owner.queryForObject("select id::text from payment where society_id = ?", String.class, societyId()));
        cancelBill(oneTimeBill(charge, flats.get(0))).andExpect(status().isOk());
        // the number typed must be the number of live bills: 2, not the 3 of the charge
        for (Object typed : new Object[] {3, 0, -2}) {
            cancelCharge(charge, typed).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("confirmLiveBills"));
        }
        cancelCharge(charge, "null").andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("confirmLiveBills"));
        api.post(admin, ChargesApi.URL + "/" + charge + "/cancel", "{\"reason\":\"abc\",\"confirmLiveBills\":2}").andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("reason"));
        api.post(admin, ChargesApi.URL + "/" + charge + "/cancel", "{\"reason\":\"line one\\u0007\",\"confirmLiveBills\":2}").andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("reason"));
        assertThat(count("bill", "status = 'ISSUED'")).isEqualTo(2);
        cancelCharge(charge, 2).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED")).andExpect(jsonPath("$.liveBills").value(0)).andExpect(jsonPath("$.cancelledBills").value(3))
                .andExpect(jsonPath("$.liveTotal").value("0.00")).andExpect(jsonPath("$.outstanding").value("0.00")).andExpect(jsonPath("$.total").value("3000.00"))
                .andExpect(jsonPath("$.cancellation.reason").value("Issued by mistake")).andExpect(jsonPath("$.cancellation.cancelledByName").isNotEmpty()).andExpect(jsonPath("$.cancellation.cancelledAt").isNotEmpty());
        assertThat(count("bill", "status = 'ISSUED'")).isZero();
        balances();
        cancelCharge(UUID.randomUUID().toString(), 1).andExpect(status().isNotFound());
    }

    @Test
    void wholeChargeRefusedNamesBill() throws Exception {
        world("CE", 3);
        String charge = charge("Lift repair", "1000.00");
        pay(flats.get(1), "10.00", "UPI0000CE01");
        pay(flats.get(2), "10.00", "UPI0000CE02");
        String number = owner.queryForObject("select bill_number from bill where id = ?::uuid", String.class, oneTimeBill(charge, flats.get(1)));
        cancelCharge(charge, 3).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("BILL_HAS_PAYMENT")).andExpect(jsonPath("$.billNumber").value(number));
        assertThat(count("bill", "status = 'CANCELLED'")).isZero();
        assertThat(count("one_time_charge", "cancelled_at is not null")).isZero();
        assertThat(count("audit_log", "action in ('BILL_CANCELLED', 'ONE_TIME_CHARGE_CANCELLED')")).isZero();
    }

    /** AC-5.5: nothing changes, cancels again or brings back an issued charge; a corrected one gets new numbers. */
    @Test
    void cancelledStaysCancelled() throws Exception {
        world("CF", 1);
        String form = ChargesApi.fixed("Lift repair", "1000.00", DUE);
        String key = UUID.randomUUID().toString();
        String token = charges.token(admin, form);
        String charge = JsonPath.read(charges.issue(admin, key, form, token).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        String bill = oneTimeBill(charge, flats.get(0));
        cancelCharge(charge, 1).andExpect(status().isOk());
        cancelCharge(charge, 1).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CHARGE_ALREADY_CANCELLED"));
        api.post(admin, "/api/v1/bills/" + bill + "/cancel", "{\"reason\":\"Wrong flat chosen\",\"version\":1}").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("BILL_ALREADY_CANCELLED"));
        charges.issue(admin, key, form, token).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED")); // the old form: the same charge, no new bill
        for (String url : new String[] {ChargesApi.URL + "/" + charge, "/api/v1/bills/" + bill}) {
            api.put(admin, url, "{}").andExpect(status().is4xxClientError());
            api.delete(admin, url).andExpect(status().is4xxClientError());
            mvc.perform(MockMvcRequestBuilders.patch(url).header("Authorization", admin.bearer()).contentType("application/json").content("{}")).andExpect(status().is4xxClientError());
        }
        assertThat(lastNumber()).isEqualTo(1);
        charge("Lift repair", "1100.00");
        assertThat(lastNumber()).isEqualTo(2);
        // bills cancelled one by one: the charge is cancelled too, without a reason of its own
        String other = charge("Painting", "10.00");
        cancelBill(oneTimeBill(other, flats.get(0))).andExpect(status().isOk());
        api.get(admin, ChargesApi.URL + "/" + other).andExpect(jsonPath("$.status").value("CANCELLED")).andExpect(jsonPath("$.cancellation").value((Object) null));
        cancelCharge(other, 1).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CHARGE_ALREADY_CANCELLED"));
    }

    @Test
    void monthCancelKeepsOneTime() throws Exception {
        society("CG", 2, "500.00", LocalDate.of(2026, 11, 30), DEC, OFF);
        useCharges();
        day(LocalDate.of(2026, 12, 1));
        run(DEC);
        day(TODAY);
        charge("Lift repair", "1000.00");
        api.post(admin, "/api/v1/bills/cancel-month", "{\"month\":\"2026-12\",\"confirmMonth\":\"2026-12\",\"reason\":\"Rates were wrong\"}").andExpect(status().isOk()).andExpect(jsonPath("$.cancelled").value(2));
        assertThat(count("bill", "kind = 'ONE_TIME' and status = 'ISSUED'")).isEqualTo(2);
        assertThat(count("bill", "kind = 'MONTHLY' and status = 'ISSUED'")).isZero();
        balances();
    }

    @Test
    void chargeCancelKeepsOthers() throws Exception {
        society("CH", 2, "500.00", LocalDate.of(2026, 11, 30), DEC, OFF);
        useCharges();
        day(LocalDate.of(2026, 12, 1));
        run(DEC);
        day(TODAY);
        String charge = charge("Lift repair", "1000.00");
        String other = charge("Lift repair", "1000.00"); // the same title and amount
        cancelCharge(charge, 2).andExpect(status().isOk());
        assertThat(count("bill", "kind = 'MONTHLY' and status = 'ISSUED'")).isEqualTo(2);
        assertThat(count("bill", "one_time_charge_id = '" + other + "' and status = 'ISSUED'")).isEqualTo(2);
        balances();
    }

    /** AC-5.7: the bill says which later bill holds its late fee and how much; the late fee stays after the cancel. */
    @Test
    void lateFeeElsewhereShown() throws Exception {
        world("CI", 1);
        String flat = flats.get(0);
        String bill = oneTimeBill(charge("Lift repair", "10000.00"), flat);
        day(LocalDate.of(2027, 2, 1));
        run(FEB);
        String feb = bill(flat, FEB);
        api.get(admin, "/api/v1/bills/" + bill).andExpect(jsonPath("$.lateFeesElsewhere.length()").value(1)).andExpect(jsonPath("$.lateFeesElsewhere[0].billNumber").value((String) JsonPath.read(feb, "$.billNumber")))
                .andExpect(jsonPath("$.lateFeesElsewhere[0].amount").value("78.90"));
        cancelBill(bill).andExpect(status().isOk());
        assertThat(dec(bill(flat, FEB), "$.total")).isEqualByComparingTo("578.90");
        assertThat(dec(account(flat), "$.totalDues")).isEqualByComparingTo("578.90");
        balances();
    }

    @Test
    void busyRefused() throws Exception {
        world("CJ", 2);
        String charge = charge("Lift repair", "1000.00");
        whileBillingIsBusy(() -> {
            cancelCharge(charge, 2).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("BILLING_BUSY"));
            cancelBill(oneTimeBill(charge, flats.get(0))).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("BILLING_BUSY"));
            return null;
        });
        assertThat(count("bill", "status = 'CANCELLED'")).isZero();
        cancelCharge(charge, 2).andExpect(status().isOk());
    }

    /** One row per bill and one for the charge; reason, no title, no name. */
    @Test
    void audit() throws Exception {
        world("CK", 2);
        String charge = charge("Lift repair", "1000.00");
        cancelCharge(charge, 2).andExpect(status().isOk());
        var ofBills = owner.queryForList("select detail::text from audit_log where society_id = ? and action = 'BILL_CANCELLED'", String.class, societyId());
        assertThat(ofBills).hasSize(2).allSatisfy(d -> {
            assertThat((String) JsonPath.read(d, "$.kind")).isEqualTo("ONE_TIME");
            assertThat((String) JsonPath.read(d, "$.chargeId")).isEqualTo(charge);
            assertThat((Boolean) JsonPath.read(d, "$.bulk")).isTrue();
            assertThat((String) JsonPath.read(d, "$.reason")).isEqualTo("Issued by mistake");
            assertThat(d).doesNotContain("Lift repair").doesNotContain("month");
        });
        var ofCharge = owner.queryForMap("select target_id::text as id, detail::text as detail from audit_log where society_id = ? and action = 'ONE_TIME_CHARGE_CANCELLED'", societyId());
        assertThat(ofCharge.get("id")).isEqualTo(charge);
        assertThat((Integer) JsonPath.read((String) ofCharge.get("detail"), "$.bills")).isEqualTo(2);
        assertThat((String) JsonPath.read((String) ofCharge.get("detail"), "$.reason")).isEqualTo("Issued by mistake");
    }
}
