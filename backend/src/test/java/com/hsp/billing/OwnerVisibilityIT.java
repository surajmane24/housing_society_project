package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.jayway.jsonpath.JsonPath;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;

/** F-005 US-16 (AC-16.1 to 16.5, B-038): what a new owner sees of what happened before he owned the flat. */
class OwnerVisibilityIT extends ResidentWorldSupport {

    private List<String> billNumbers(LoggedIn me) throws Exception {
        String page = api.get(me, "/api/v1/my-bills").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(page, "$.items[*].billNumber");
    }

    private List<String> receipts(LoggedIn me) throws Exception {
        String page = api.get(me, "/api/v1/my-payments").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(page, "$.items[*].receiptNumber");
    }

    @Test
    void bills() throws Exception {
        residentWorld("OA");
        String dec = billId(flat, YearMonth.of(2026, 12));
        String jan = billId(flat, YearMonth.of(2027, 1));
        String feb = billId(flat, YearMonth.of(2027, 2));
        LoggedIn n = as(newOwner);
        // December is paid and dated before 10-Jan: not seen. January is dated before, but it was paid in part by a live payment of 20-Jan and
        // has been paid in full on 2-Feb by a live payment received after the date: seen (AC-16.3). February is dated after: seen.
        assertThat(JsonPath.<List<String>>read(api.get(n, "/api/v1/my-bills").andReturn().getResponse().getContentAsString(), "$.items[*].id")).containsExactlyInAnyOrder(jan, feb);
        api.get(n, "/api/v1/my-bills/" + dec).andExpect(status().isNotFound());
        api.get(n, "/api/v1/my-bills/" + jan).andExpect(status().isOk());
        api.get(n, "/api/v1/my-bills/" + feb).andExpect(status().isOk());
        assertThat(billNumbers(n)).hasSize(2);
    }

    @Test
    void anOldBillThatIsStillOpenIsSeenWhateverItsDate() throws Exception {
        residentWorld("OB");
        String jan = billId(flat, YearMonth.of(2027, 1));
        // reverse the payment D of 2-Feb and the payment C of 20-Jan: January is open again
        reverse(payD);
        reverse(payC);
        // before: the payments seen. Now the open January bill is seen because it has something to pay
        LoggedIn n = as(newOwner);
        api.get(n, "/api/v1/my-bills/" + jan).andExpect(status().isOk());
        // a paid old bill with only old payments is not seen: pay everything with a payment received before 10-Jan is impossible now, so check December
        api.get(n, "/api/v1/my-bills/" + billId(flat, YearMonth.of(2026, 12))).andExpect(status().isNotFound());
    }

    @Test
    void payments() throws Exception {
        residentWorld("OC");
        LoggedIn n = as(newOwner);
        List<String> numbers = receipts(n);
        assertThat(numbers).hasSize(2); // payments C (20-Jan) and D (2-Feb), newest first
        String page = api.get(n, "/api/v1/my-payments").andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(page, "$.items[*].id")).containsExactly(payD, payC);
        api.get(n, "/api/v1/my-payments/" + payA).andExpect(status().isNotFound());
        api.get(n, "/api/v1/my-payments/" + payB).andExpect(status().isNotFound());
        api.get(n, "/api/v1/my-payments/" + payC).andExpect(status().isOk());
        api.get(n, "/api/v1/my-payments/" + payD).andExpect(status().isOk());
    }

    @Test
    void theSumOfEarlierPaymentsHasNoNumberAndNoDate() throws Exception {
        residentWorld("OD");
        String jan = billId(flat, YearMonth.of(2027, 1));
        LoggedIn n = as(newOwner);
        String details = api.get(n, "/api/v1/my-bills/" + jan).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        // January was paid by B 1,000.00 (5-Jan, before his date), C 500.00 and D 2,337.50
        assertThat(new java.math.BigDecimal(JsonPath.read(details, "$.settlement.earlierPayments").toString())).isEqualByComparingTo("1000.00");
        List<String> receiptsShown = JsonPath.read(details, "$.settlement.allocations[*].receiptNumber");
        assertThat(receiptsShown).hasSize(2);
        String payerReceiptOfB = owner.queryForObject("select receipt_number from payment where id = ?::uuid", String.class, payB);
        assertThat(details).doesNotContain(payerReceiptOfB);
        assertThat(details).doesNotContain("2027-01-05");
        // the committee sees all three
        String committee = api.get(admin, "/api/v1/bills/" + jan).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(committee, "$.settlement.allocations[*].receiptNumber")).hasSize(3);
    }

    @Test
    void withoutDate() throws Exception {
        residentWorld("OE");
        ownerWithoutDate(newOwner);
        LoggedIn n = as(newOwner);
        assertThat(billNumbers(n)).hasSize(3);
        assertThat(receipts(n)).hasSize(4);
        api.get(n, "/api/v1/my-payments/" + payA).andExpect(status().isOk());
        String details = api.get(n, "/api/v1/my-bills/" + billId(flat, YearMonth.of(2027, 1))).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<Object>read(details, "$.settlement.earlierPayments")).isNull();
        assertThat(JsonPath.<List<String>>read(details, "$.settlement.allocations[*].receiptNumber")).hasSize(3);
    }

    @Test
    void tenantSeesFromMoveInOnly() throws Exception {
        residentWorld("OF");
        LoggedIn t = as(tenant);
        // bills dated on or after 15-Jan: only February
        assertThat(billNumbers(t)).hasSize(1);
        api.get(t, "/api/v1/my-bills/" + billId(flat, YearMonth.of(2027, 1))).andExpect(status().isNotFound());
        // payments received on or after 15-Jan: C and D
        assertThat(receipts(t)).hasSize(2);
        api.get(t, "/api/v1/my-payments/" + payB).andExpect(status().isNotFound());
        api.get(t, "/api/v1/my-payments/" + payC).andExpect(status().isOk());
    }

    @Test
    void notFoundInListDetailsAndByAnotherResident() throws Exception {
        residentWorld("OG");
        var stranger = BillsApiSupport.person(login, admin, "Stan Stranger", com.hsp.common.security.Role.OWNER);
        LoggedIn s = as(stranger);
        assertThat(billNumbers(s)).isEmpty();
        assertThat(receipts(s)).isEmpty();
        api.get(s, "/api/v1/my-bills/" + billId(flat, YearMonth.of(2027, 2))).andExpect(status().isNotFound());
        api.get(s, "/api/v1/my-payments/" + payD).andExpect(status().isNotFound());
        api.get(s, "/api/v1/my-payments?flatId=" + flat).andExpect(status().isOk());
        String filtered = api.get(s, "/api/v1/my-payments?flatId=" + flat).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<Integer>read(filtered, "$.totalItems")).isZero();
    }
}
