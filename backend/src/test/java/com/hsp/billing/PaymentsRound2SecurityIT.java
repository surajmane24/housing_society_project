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
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * F-005 security tester, round 2 (2026-12-21): own attacks on SEC-1 after the fix. A tenant, a former owner, a new owner with a "since"
 * date, a family member and a resident of another flat, on the payment JSON, the receipt PDF, direct ids and extra parameters; and what a
 * tenant can work out from the folded "Other dues of the flat" amount (residual risk).
 */
class PaymentsRound2SecurityIT extends ResidentWorldSupport {

    String pay6000;
    String decNumber;
    String decBillId;

    /** Two flats. Flat 1: opening dues 1,500.00, December bill 3,837.50 dated 1-Dec, payment 6,000.00 on 22-Dec (opening, bill, advance 662.50). */
    void world(String wing) throws Exception {
        society(wing, 2, "3837.50", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), interest("12.00", 0));
        flat = flats.get(0);
        api.put(admin, "/api/v1/opening-balances", "{\"asOn\":\"2026-11-30\",\"setupVersion\":null,\"rows\":[{\"flatId\":\"" + flat + "\",\"owes\":\"1500.00\",\"advance\":null,\"version\":null}]}")
                .andExpect(status().isOk());
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
        String dec = bill(flat, YearMonth.of(2026, 12));
        decNumber = JsonPath.read(dec, "$.billNumber");
        decBillId = JsonPath.read(dec, "$.id");
        day(LocalDate.of(2026, 12, 22));
        pay6000 = pay(flat, "6000.00", "UPI60000099");
    }

    String json(LoggedIn who, String path) throws Exception {
        return api.get(who, path).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    int code(LoggedIn who, String path) throws Exception {
        return api.get(who, path).andReturn().getResponse().getStatus();
    }

    String pdf(LoggedIn who, String path) throws Exception {
        return PdfText.of(api.get(who, path).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray());
    }

    static String billOnly(String n) {
        return "(?<![A-Za-z0-9/])" + java.util.regex.Pattern.quote(n);
    }

    BigDecimal sum(String details) {
        List<Object> amounts = JsonPath.read(details, "$.receiptAllocations[*].amount");
        return amounts.stream().map(o -> new BigDecimal(o.toString())).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    List<String> kinds(String details) {
        return JsonPath.read(details, "$.receiptAllocations[*].kind");
    }

    /** The tenant: JSON, PDF, extra parameters meant to widen the view, and every field of the OTHER row. */
    @Test
    void aTenantCannotWidenTheViewByParametersAndTheOtherRowHasNoDetail() throws Exception {
        world("XA");
        Member tenant = BillsApiSupport.person(login, admin, "Tia Tenant", Role.TENANT);
        BillsApiSupport.addTenant(api, admin, flat, tenant, "2026-12-20");
        LoggedIn t = as(tenant);
        String base = "/api/v1/my-payments/" + pay6000;
        for (String url : List.of(base, base + "?view=committee", base + "?relation=OWNER&asOwner=true", base + "?flatId=" + flat + "&role=ADMIN", base + "?include=currentUse,allocations")) {
            String body = json(t, url);
            assertThat(kinds(body)).as(url).containsExactly("OTHER");
            assertThat(sum(body)).as(url).isEqualByComparingTo("6000.00");
            assertThat(body).as(url).doesNotContain("OPENING").doesNotContain("ADVANCE").doesNotContainPattern(billOnly(decNumber)).doesNotContain(decBillId);
            assertThat(JsonPath.<Object>read(body, "$.currentUse")).as("no current use for a resident").isNull();
            assertThat(JsonPath.<Object>read(body, "$.version")).isNull();
        }
        Map<String, Object> row = JsonPath.read(json(t, base), "$.receiptAllocations[0]");
        for (String k : List.of("billId", "billNumber", "billingMonth", "dueDate", "duesBefore", "outstandingAfter")) {
            assertThat(row.get(k)).as(k).isNull();
        }
        // PDF, also with junk parameters
        for (String url : List.of(base + "/receipt", base + "/receipt?full=true")) {
            String text = pdf(t, url);
            assertThat(text).contains("Other dues of the flat").doesNotContainIgnoringCase("opening").doesNotContainIgnoringCase("advance").doesNotContainIgnoringCase("dues before")
                    .doesNotContainPattern(billOnly(decNumber)).doesNotContain("1,500.00").doesNotContain("3,837.50").doesNotContain("662.50");
        }
        // direct ids of everything behind the row
        assertThat(code(t, "/api/v1/my-bills/" + decBillId)).isEqualTo(404);
        assertThat(code(t, "/api/v1/my-bills/" + decBillId + "/pdf")).isEqualTo(404);
        // the committee's endpoints stay closed
        for (String p : List.of("/api/v1/payments/" + pay6000, "/api/v1/payments/" + pay6000 + "/receipt", "/api/v1/flat-accounts/" + flat, "/api/v1/payments", "/api/v1/dues")) {
            assertThat(code(t, p)).as(p).isEqualTo(403);
        }
        // the list of his payments carries no allocation rows at all
        String list = json(t, "/api/v1/my-payments");
        assertThat(list).doesNotContain("receiptAllocations").doesNotContain("OPENING").doesNotContain("ADVANCE");
    }

    /** A family member (role) and a person with a family link only: refused on the payment, the receipt and the dues. */
    @Test
    void aFamilyMemberIsRefused() throws Exception {
        world("XB");
        Member family = BillsApiSupport.person(login, admin, "Fay Family", Role.FAMILY_MEMBER);
        LoggedIn f = as(family);
        for (String p : List.of("/api/v1/my-payments/" + pay6000, "/api/v1/my-payments/" + pay6000 + "/receipt", "/api/v1/payments/" + pay6000, "/api/v1/payments/" + pay6000 + "/receipt")) {
            assertThat(code(f, p)).as(p).isEqualTo(403);
        }
    }

    /** A resident of another flat (owner and tenant): not found with the id of this flat's payment, in JSON and PDF. */
    @Test
    void aResidentOfAnotherFlatGetsNotFound() throws Exception {
        world("XC");
        Member o2 = BillsApiSupport.person(login, admin, "Olive Other", Role.OWNER);
        BillsApiSupport.addOwner(api, admin, flats.get(1), o2);
        Member t2 = BillsApiSupport.person(login, admin, "Theo Other", Role.TENANT);
        BillsApiSupport.addTenant(api, admin, flats.get(1), t2, "2026-01-01");
        for (Member m : List.of(o2, t2)) {
            LoggedIn who = as(m);
            for (String p : List.of("/api/v1/my-payments/" + pay6000, "/api/v1/my-payments/" + pay6000 + "/receipt", "/api/v1/my-payments/" + pay6000 + "?flatId=" + flats.get(1),
                    "/api/v1/my-bills/" + decBillId, "/api/v1/my-bills/" + decBillId + "/pdf")) {
                assertThat(code(who, p)).as(p).isEqualTo(404);
            }
            assertThat(JsonPath.<Integer>read(json(who, "/api/v1/my-payments?flatId=" + flat), "$.totalItems")).isZero();
        }
    }

    /** A former owner (link ended) and a new owner whose "since" date is after the payment: not found. A new owner since the payment day: owner rows. */
    @Test
    void formerOwnerAndNewOwnerSinceDates() throws Exception {
        world("XD");
        Member old = BillsApiSupport.person(login, admin, "Olga Oldowner", Role.OWNER);
        BillsApiSupport.addOwner(api, admin, flat, old);
        assertThat(code(as(old), "/api/v1/my-payments/" + pay6000)).isEqualTo(200);
        owner.update("update flat_link set moved_out_on = date '2026-12-23', end_reason = 'MOVED_OUT' where member_id = ? and relation = 'OWNER'", old.getId());
        LoggedIn gone = as(old);
        assertThat(code(gone, "/api/v1/my-payments/" + pay6000)).isEqualTo(404);
        assertThat(code(gone, "/api/v1/my-payments/" + pay6000 + "/receipt")).isEqualTo(404);
        Member later = BillsApiSupport.person(login, admin, "Late Owner", Role.OWNER);
        addOwnerSince(later, "2026-12-22");
        owner.update("update flat_link set moved_in_on = date '2026-12-23' where member_id = ? and relation = 'OWNER'", later.getId());
        assertThat(code(as(later), "/api/v1/my-payments/" + pay6000)).isEqualTo(404);
        assertThat(code(as(later), "/api/v1/my-payments/" + pay6000 + "/receipt")).isEqualTo(404);
        Member same = BillsApiSupport.person(login, admin, "Same Owner", Role.OWNER);
        addOwnerSince(same, "2026-12-22");
        String mine = json(as(same), "/api/v1/my-payments/" + pay6000);
        assertThat(kinds(mine)).containsExactly("OPENING", "BILL", "ADVANCE");
        assertThat(sum(mine)).isEqualByComparingTo("6000.00");
    }

    /** A tenant whose link is dated before the bill sees the bill row and one OTHER row; the rows add up. */
    @Test
    void anEarlierTenantSeesHisBillAndOneOtherRow() throws Exception {
        world("XE");
        Member tenant = BillsApiSupport.person(login, admin, "Early Tenant", Role.TENANT);
        BillsApiSupport.addTenant(api, admin, flat, tenant, "2026-11-01");
        String mine = json(as(tenant), "/api/v1/my-payments/" + pay6000);
        assertThat(kinds(mine)).containsExactly("BILL", "OTHER");
        assertThat(sum(mine)).isEqualByComparingTo("6000.00");
        assertThat(JsonPath.<Object>read(mine, "$.receiptAllocations[1].amount").toString()).isEqualTo("2162.50");
        String text = pdf(as(tenant), "/api/v1/my-payments/" + pay6000 + "/receipt");
        assertThat(text).containsPattern(billOnly(decNumber)).contains("Other dues of the flat").doesNotContainIgnoringCase("opening").doesNotContainIgnoringCase("advance");
    }

    /**
     * Residual risk (SEC-1 round 2, Low): the folded amount is an aggregate of everything hidden. When a payment settles only one hidden kind
     * the aggregate IS that kind: a payment of 1,000.00 after all dues are paid is all advance; a payment of exactly the opening dues is the
     * opening dues. A tenant can then read the figure, though not its kind with certainty. This test documents the behaviour; it is not a fix.
     */
    @Test
    void theFoldedAmountEqualsTheHiddenKindWhenOnlyOneKindIsHidden() throws Exception {
        world("XF");
        Member tenant = BillsApiSupport.person(login, admin, "Tia Tenant", Role.TENANT);
        BillsApiSupport.addTenant(api, admin, flat, tenant, "2026-12-20");
        day(LocalDate.of(2026, 12, 23));
        String adv = pay(flat, "1000.00", "UPI10000001");
        String mine = json(as(tenant), "/api/v1/my-payments/" + adv);
        assertThat(kinds(mine)).containsExactly("OTHER");
        assertThat(JsonPath.<Object>read(mine, "$.receiptAllocations[0].amount").toString()).isEqualTo("1000.00");
        // the flat's dues for him show nothing outstanding and no advance: the 1,000.00 is not explained to him
        String dues = json(as(tenant), "/api/v1/my-dues");
        assertThat(JsonPath.<Map<String, Object>>read(dues, "$.flats[0]").get("advance")).isNull();
    }
}
