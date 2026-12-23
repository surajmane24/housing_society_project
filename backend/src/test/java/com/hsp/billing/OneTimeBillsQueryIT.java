package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** F-006 AC-3.8, 4.3, 4.4: one-time bills in the committee's bills list, bill details, flat account and payments. */
class OneTimeBillsQueryIT extends OneTimeSupport {

    private static final YearMonth DEC = YearMonth.of(2026, 12);

    private void expect(String query, int bills, String liveTotal, String outstanding) throws Exception {
        api.get(admin, "/api/v1/bills" + query).andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(bills)).andExpect(jsonPath("$.liveTotal").value(liveTotal)).andExpect(jsonPath("$.outstandingTotal").value(outstanding));
    }

    @Test
    void kindFilterAndSummary() throws Exception {
        society("BQ", 2, "500.00", LocalDate.of(2026, 11, 30), DEC, OFF);
        useCharges();
        day(LocalDate.of(2026, 12, 1));
        run(DEC);
        day(TODAY);
        String lift = charges.issueId(admin, ChargesApi.fixed("Lift repair", "1000.00", DUE));
        day(LocalDate.of(2027, 1, 5));
        String fine = charges.issueId(admin, ChargesApi.fixed("Parking fine", "250.00", LocalDate.of(2027, 1, 20), flats.get(0)));
        pay(flats.get(1), "700.00", "UPI0000BQ01"); // 500.00 to December, 200.00 to the lift charge
        expect("", 5, "3250.00", "2550.00");
        expect("?kind=MONTHLY", 2, "1000.00", "500.00");
        expect("?kind=ONE_TIME", 3, "2250.00", "2050.00");
        expect("?chargeId=" + lift, 2, "2000.00", "1800.00");
        expect("?chargeId=" + lift + "&kind=MONTHLY", 0, "0.00", "0.00");
        expect("?chargeId=" + UUID.randomUUID(), 0, "0.00", "0.00");
        // R-3: the month filter takes a one-time bill by the month of its bill date
        expect("?month=2026-12", 4, "3000.00", "2300.00");
        expect("?month=2027-01", 1, "250.00", "250.00");
        // the filters of F-004 and F-005 work for both kinds
        expect("?flatId=" + flats.get(0), 3, "1750.00", "1750.00");
        expect("?paymentStatus=PARTLY_PAID", 1, "1000.00", "800.00");
        expect("?paymentStatus=PAID", 1, "500.00", "0.00");
        expect("?overdue=true", 1, "500.00", "500.00");
        expect("?search=BQ-2", 2, "1500.00", "800.00");
        api.get(admin, "/api/v1/bills?kind=WEEKLY").andExpect(status().isBadRequest());
        // R-2: newest bill date first, then the flat; a one-time bill has a title and no month, a monthly bill the other way round
        api.get(admin, "/api/v1/bills").andExpect(jsonPath("$.items[*].flatLabel").value(org.hamcrest.Matchers.contains("BQ-1", "BQ-1", "BQ-2", "BQ-1", "BQ-2")))
                .andExpect(jsonPath("$.items[0].title").value("Parking fine")).andExpect(jsonPath("$.items[0].kind").value("ONE_TIME")).andExpect(jsonPath("$.items[0].billingMonth").value((Object) null))
                .andExpect(jsonPath("$.items[4].kind").value("MONTHLY")).andExpect(jsonPath("$.items[4].title").value((Object) null)).andExpect(jsonPath("$.items[4].billingMonth").value("2026-12"));
        api.get(admin, "/api/v1/bills?sort=billDate,asc").andExpect(jsonPath("$.items[4].title").value("Parking fine"));
        // a cancelled one-time bill stays in the list and leaves the sums
        api.post(admin, "/api/v1/bills/" + oneTimeBill(fine, flats.get(0)) + "/cancel", "{\"reason\":\"Not his car\",\"version\":0}").andExpect(status().isOk());
        expect("?kind=ONE_TIME", 3, "2000.00", "1800.00");
        expect("?kind=ONE_TIME&status=CANCELLED", 1, "0.00", "0.00");
    }

    @Test
    void details() throws Exception {
        society("BR", 1, "500.00", TODAY, YearMonth.of(2027, 1), interest("12.00", 5));
        useCharges();
        String flat = flats.get(0);
        owner.update("update billing_settings set bill_note = 'Pay by UPI' where society_id = ?", societyId());
        String form = ChargesApi.form("Lift repair", "REPAIRS", "Decided in the SGM of 12-Dec", "FIXED_PER_FLAT", "\"1000.00\"", "ALL_FLATS", List.of(), DUE);
        String charge = charges.issueId(admin, form);
        String bill = oneTimeBill(charge, flat);
        pay(flat, "400.00", "UPI0000BR01");
        api.get(admin, "/api/v1/bills/" + bill).andExpect(status().isOk()).andExpect(jsonPath("$.kind").value("ONE_TIME")).andExpect(jsonPath("$.title").value("Lift repair")).andExpect(jsonPath("$.category").value("REPAIRS"))
                .andExpect(jsonPath("$.description").value("Decided in the SGM of 12-Dec")).andExpect(jsonPath("$.oneTimeChargeId").value(charge)).andExpect(jsonPath("$.billingMonth").value((Object) null))
                .andExpect(jsonPath("$.billDate").value("2026-12-23")).andExpect(jsonPath("$.dueDate").value("2027-01-07")).andExpect(jsonPath("$.flatLabel").value("BR-1")).andExpect(jsonPath("$.note").value("Pay by UPI"))
                .andExpect(jsonPath("$.society.name").isNotEmpty()).andExpect(jsonPath("$.lines.length()").value(1)).andExpect(jsonPath("$.lines[0].headName").value("Lift repair"))
                .andExpect(jsonPath("$.lines[0].source").value("ONE_TIME_CHARGE")).andExpect(jsonPath("$.lines[0].method").value("FIXED_PER_FLAT")).andExpect(jsonPath("$.lines[0].amount").value("1000.00"))
                .andExpect(jsonPath("$.lateFeeRule.graceDays").value(5)).andExpect(jsonPath("$.settlement.outstanding").value("600.00")).andExpect(jsonPath("$.settlement.paymentStatus").value("PARTLY_PAID"));
        // a cancelled one: reason, when and who
        String other = oneTimeBill(charges.issueId(admin, ChargesApi.fixed("Second", "10.00", DUE)), flat);
        api.post(admin, "/api/v1/bills/" + other + "/cancel", "{\"reason\":\"Issued by mistake\",\"version\":0}").andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Second")).andExpect(jsonPath("$.oneTimeChargeId").isNotEmpty());
        api.get(admin, "/api/v1/bills/" + other).andExpect(jsonPath("$.status").value("CANCELLED")).andExpect(jsonPath("$.cancelReason").value("Issued by mistake")).andExpect(jsonPath("$.cancelledByName").isNotEmpty())
                .andExpect(jsonPath("$.cancelledAt").isNotEmpty());
    }

    /** AC-3.8: preview, result, details and flat account of a payment name the one-time bill by its title, a monthly bill by its month. */
    @Test
    void paymentRowHasTitle() throws Exception {
        society("BS", 1, "500.00", LocalDate.of(2026, 11, 30), DEC, OFF);
        useCharges();
        String flat = flats.get(0);
        day(LocalDate.of(2026, 12, 1));
        run(DEC);
        day(TODAY);
        charges.issueId(admin, ChargesApi.fixed("Lift repair", "1000.00", DUE));
        String account = account(flat);
        rows(account, "$.dues");
        String preview = api.post(admin, "/api/v1/payments/preview", "{\"flatId\":\"" + flat + "\",\"amount\":\"1600.00\"}").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        rows(preview, "$.allocations");
        String payment = pay(flat, "1600.00", "UPI0000BS01");
        String details = api.get(admin, "/api/v1/payments/" + payment).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        rows(details, "$.receiptAllocations");
        rows(details, "$.currentUse");
        assertThat((String) JsonPath.read(details, "$.receiptAllocations[2].kind")).isEqualTo("ADVANCE");
        assertThat((Object) JsonPath.read(details, "$.receiptAllocations[2].billKind")).isNull();
    }

    private static void rows(String json, String path) {
        assertThat((String) JsonPath.read(json, path + "[0].billKind")).isEqualTo("MONTHLY");
        assertThat((String) JsonPath.read(json, path + "[0].billingMonth")).isEqualTo("2026-12");
        assertThat((Object) JsonPath.read(json, path + "[0].title")).isNull();
        assertThat((String) JsonPath.read(json, path + "[1].kind")).isEqualTo("BILL");
        assertThat((String) JsonPath.read(json, path + "[1].billKind")).isEqualTo("ONE_TIME");
        assertThat((String) JsonPath.read(json, path + "[1].title")).isEqualTo("Lift repair");
        assertThat((Object) JsonPath.read(json, path + "[1].billingMonth")).isNull();
    }
}
