package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.pdf.PdfText;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.Member;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * F-005 tester, round 3 (2026-12-21): re-check of SEC-1 (manager ruling 2). A person who is owner of one flat and tenant of another, a
 * payment whose bill was cancelled after the payment was reversed, and "the rows always add up to the payment" for every viewer.
 */
class PaymentsRound3TesterIT extends ResidentWorldSupport {

    String payment6000;
    String decNumber;

    /** Two flats; flat 1 has opening dues of 1,500.00, December billed, a payment of 6,000.00 (opening, December, advance). */
    void world(String wing) throws Exception {
        society(wing, 2, "3837.50", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), interest("12.00", 0));
        flat = flats.get(0);
        api.put(admin, "/api/v1/opening-balances", "{\"asOn\":\"2026-11-30\",\"setupVersion\":null,\"rows\":[{\"flatId\":\"" + flat + "\",\"owes\":\"1500.00\",\"advance\":null,\"version\":null}]}")
                .andExpect(status().isOk());
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
        decNumber = JsonPath.read(bill(flat, YearMonth.of(2026, 12)), "$.billNumber");
        day(LocalDate.of(2026, 12, 22));
        payment6000 = pay(flat, "6000.00", "UPI60000077");
    }

    String json(LoggedIn who, String path) throws Exception {
        return api.get(who, path).andReturn().getResponse().getContentAsString();
    }

    String pdf(LoggedIn who, String path) throws Exception {
        return PdfText.of(api.get(who, path).andReturn().getResponse().getContentAsByteArray());
    }

    static String billOnly(String n) {
        return "(?<![A-Za-z0-9/])" + java.util.regex.Pattern.quote(n);
    }

    BigDecimal sum(String details) {
        List<Object> amounts = JsonPath.read(details, "$.receiptAllocations[*].amount");
        return amounts.stream().map(o -> new BigDecimal(o.toString())).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Tenant of the payment's flat but owner of ANOTHER flat: the ownership elsewhere gives no right here. */
    @Test
    void ownerOfAnotherFlatAndTenantOfThisOneSeesOneOtherRow() throws Exception {
        world("RA");
        Member both = BillsApiSupport.person(login, admin, "Bina Both", Role.OWNER);
        BillsApiSupport.addOwner(api, admin, flats.get(1), both);
        BillsApiSupport.addTenant(api, admin, flat, both, "2026-12-20");
        String mine = json(as(both), "/api/v1/my-payments/" + payment6000);
        assertThat(JsonPath.<List<String>>read(mine, "$.receiptAllocations[*].kind")).containsExactly("OTHER");
        assertThat(sum(mine)).isEqualByComparingTo("6000.00");
        String text = pdf(as(both), "/api/v1/my-payments/" + payment6000 + "/receipt");
        assertThat(text).contains("Other dues of the flat").doesNotContainIgnoringCase("opening").doesNotContainIgnoringCase("advance")
                .doesNotContainIgnoringCase("dues before").doesNotContainPattern(billOnly(decNumber));
    }

    /** The other way round: owner of this flat and tenant of another flat sees every row of this flat's payment. */
    @Test
    void ownerOfThisFlatAndTenantOfAnotherSeesEveryRow() throws Exception {
        world("RB");
        Member both = BillsApiSupport.person(login, admin, "Rina Both", Role.OWNER);
        BillsApiSupport.addOwner(api, admin, flat, both);
        BillsApiSupport.addTenant(api, admin, flats.get(1), both, "2026-12-01");
        String mine = json(as(both), "/api/v1/my-payments/" + payment6000);
        assertThat(JsonPath.<List<String>>read(mine, "$.receiptAllocations[*].kind")).containsExactly("OPENING", "BILL", "ADVANCE");
        assertThat(sum(mine)).isEqualByComparingTo("6000.00");
    }

    /** Owner since a day between the bill and the payment (before the payment): still every row, adding up. */
    @Test
    void anOwnerSinceBeforeThePaymentSeesEveryRowThatAddsUp() throws Exception {
        world("RC");
        Member o = BillsApiSupport.person(login, admin, "Olga Owner", Role.OWNER);
        addOwnerSince(o, "2026-12-10");
        String mine = json(as(o), "/api/v1/my-payments/" + payment6000);
        assertThat(sum(mine)).isEqualByComparingTo("6000.00");
        assertThat(JsonPath.<List<String>>read(mine, "$.receiptAllocations[*].kind")).doesNotContain("OTHER");
    }

    /** The committee's JSON and PDF show every row and the rows add up. */
    @Test
    void theCommitteeSeesEveryRowInJsonAndPdf() throws Exception {
        world("RD");
        String c = json(admin, "/api/v1/payments/" + payment6000);
        assertThat(JsonPath.<List<String>>read(c, "$.receiptAllocations[*].kind")).containsExactly("OPENING", "BILL", "ADVANCE");
        assertThat(sum(c)).isEqualByComparingTo("6000.00");
        assertThat(pdf(admin, "/api/v1/payments/" + payment6000 + "/receipt")).containsPattern(billOnly(decNumber)).contains("Dues before").contains("Advance").doesNotContain("Other dues");
    }

    /** A payment that was reversed, then its bill cancelled: every viewer still gets a clean answer and the rows add up. */
    @Test
    void aPaymentWhoseBillWasCancelledLaterStillShowsCleanly() throws Exception {
        world("RE");
        Member tenant = BillsApiSupport.person(login, admin, "Tia Tenant", Role.TENANT);
        BillsApiSupport.addTenant(api, admin, flat, tenant, "2026-12-20");
        Member owner = BillsApiSupport.person(login, admin, "Omar Owner", Role.OWNER);
        BillsApiSupport.addOwner(api, admin, flat, owner);
        reverse(payment6000);
        String billId = JsonPath.read(bill(flat, YearMonth.of(2026, 12)), "$.id");
        api.post(admin, "/api/v1/bills/" + billId + "/cancel", "{\"reason\":\"Wrong owner name\",\"version\":" + JsonPath.<Integer>read(bill(flat, YearMonth.of(2026, 12)), "$.version") + "}")
                .andExpect(status().isOk());
        for (LoggedIn who : List.of(as(tenant), as(owner))) {
            String mine = json(who, "/api/v1/my-payments/" + payment6000);
            assertThat(sum(mine)).isEqualByComparingTo("6000.00");
            api.get(who, "/api/v1/my-payments/" + payment6000 + "/receipt").andExpect(status().isOk());
        }
        String t = json(as(tenant), "/api/v1/my-payments/" + payment6000);
        assertThat(JsonPath.<List<String>>read(t, "$.receiptAllocations[*].kind")).containsExactly("OTHER");
        assertThat(pdf(as(tenant), "/api/v1/my-payments/" + payment6000 + "/receipt")).doesNotContainPattern(billOnly(decNumber)).doesNotContainIgnoringCase("opening");
        String c = json(admin, "/api/v1/payments/" + payment6000);
        assertThat(sum(c)).isEqualByComparingTo("6000.00");
        api.get(admin, "/api/v1/payments/" + payment6000 + "/receipt").andExpect(status().isOk());
    }
}
