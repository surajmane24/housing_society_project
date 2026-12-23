package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.pdf.PdfText;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.Member;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * F-006 US-6 for the resident kinds with a different rule: an owner with an "owner since" date, an owner without a date, a tenant; and those
 * who see nothing: a former owner, the owner of another flat, a family member.
 *
 * <pre>
 *  23-Dec  "Old levy" 100.00 for flat 1, paid the same day       28-Dec  "Secret earlier charge" 1,000.00 for flat 1 (due 12-Jan)
 *  10-Jan  owner N since 10-Jan      15-Jan  tenant T moves in    20-Jan  "Festival fund" 500.00 for all flats (due 04-Feb)
 *  22-Jan  payment 1,200.00: 1,000.00 to the earlier charge, 200.00 to the festival fund
 * </pre>
 */
class OneTimeResidentIT extends ResidentWorldSupport {

    private static final String OLD = "Old levy";
    private static final String EARLIER = "Secret earlier charge";
    private static final String FESTIVAL = "Festival fund";

    private Member undated;
    private Member former;
    private Member neighbour;
    private String oldBill;
    private String earlierBill;
    private String festivalBill;
    private String neighbourBill;
    private String festivalCharge;
    private String payment;

    private String billOf(String charge, String ofFlat) {
        return owner.queryForObject("select id::text from bill where one_time_charge_id = ?::uuid and flat_id = ?::uuid", String.class, charge, ofFlat);
    }

    private void world(String wing) throws Exception {
        society(wing, 2, "500.00", OneTimeSupport.TODAY, YearMonth.of(2027, 6), interest("12.00", 0));
        ChargesApi charges = new ChargesApi(mvc);
        flat = flats.get(0);
        oldBill = billOf(charges.issueId(admin, ChargesApi.fixed(OLD, "100.00", OneTimeSupport.DUE, flat)), flat);
        pay(flat, "100.00", "UPI0000OLD1");
        undated = BillsApiSupport.person(login, admin, "Uma Undated", Role.OWNER);
        former = BillsApiSupport.person(login, admin, "Fred Former", Role.OWNER);
        neighbour = BillsApiSupport.person(login, admin, "Nora Neighbour", Role.OWNER);
        newOwner = BillsApiSupport.person(login, admin, "Nina Owner", Role.OWNER);
        tenant = BillsApiSupport.person(login, admin, "Tara Tenant", Role.TENANT);
        addOwnerSince(undated, "2026-12-01");
        ownerWithoutDate(undated);
        addOwnerSince(former, "2026-12-01");
        BillsApiSupport.addOwner(api, admin, flats.get(1), neighbour);
        day(LocalDate.of(2026, 12, 28));
        earlierBill = billOf(charges.issueId(admin, ChargesApi.fixed(EARLIER, "1000.00", LocalDate.of(2027, 1, 12), flat)), flat);
        day(LocalDate.of(2027, 1, 10));
        owner.update("update flat_link set moved_out_on = date '2027-01-10', end_reason = 'TRANSFER' where member_id = ? and moved_out_on is null", former.getId());
        addOwnerSince(newOwner, "2027-01-10");
        day(LocalDate.of(2027, 1, 15));
        BillsApiSupport.addTenant(api, admin, flat, tenant, "2027-01-15");
        day(LocalDate.of(2027, 1, 20));
        festivalCharge = charges.issueId(admin, ChargesApi.fixed(FESTIVAL, "500.00", LocalDate.of(2027, 2, 4)));
        festivalBill = billOf(festivalCharge, flat);
        neighbourBill = billOf(festivalCharge, flats.get(1));
        day(LocalDate.of(2027, 1, 22));
        payment = pay(flat, "1200.00", "UPI0000PAY1");
    }

    private String json(LoggedIn who, String path) throws Exception {
        return api.get(who, path).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private String pdf(LoggedIn who, String path) throws Exception {
        return PdfText.of(api.get(who, path).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray());
    }

    private List<String> titles(LoggedIn who) throws Exception {
        return JsonPath.read(json(who, "/api/v1/my-bills"), "$.items[*].title");
    }

    /** AC-6.1: without a date everything of the flat; with a date the bills since then and an earlier one paid (or open) since then, not an old paid one. */
    @Test
    void ownerList() throws Exception {
        world("OA");
        assertThat(titles(as(undated))).containsExactly(FESTIVAL, EARLIER, OLD);
        LoggedIn n = as(newOwner);
        assertThat(titles(n)).containsExactly(FESTIVAL, EARLIER);
        api.get(n, "/api/v1/my-bills").andExpect(jsonPath("$.items[0].kind").value("ONE_TIME")).andExpect(jsonPath("$.items[0].total").value("500.00")).andExpect(jsonPath("$.items[0].dueDate").value("2027-02-04"))
                .andExpect(jsonPath("$.items[0].paymentStatus").value("PARTLY_PAID")).andExpect(jsonPath("$.items[0].outstanding").value("300.00")).andExpect(jsonPath("$.items[0].billingMonth").value((Object) null));
        String all = json(n, "/api/v1/my-bills") + json(n, "/api/v1/my-dues") + json(n, "/api/v1/my-payments/" + payment);
        assertThat(all).doesNotContain(OLD);
        // the details: everything of the bill, but never the id of the charge (committee only)
        for (Member m : List.of(undated, newOwner, tenant)) {
            String bill = json(as(m), "/api/v1/my-bills/" + festivalBill);
            assertThat((String) JsonPath.read(bill, "$.title")).isEqualTo(FESTIVAL);
            assertThat((String) JsonPath.read(bill, "$.category")).isEqualTo("REPAIRS");
            assertThat((Object) JsonPath.read(bill, "$.oneTimeChargeId")).as("%s", m.getId()).isNull();
            assertThat(bill).doesNotContain(festivalCharge);
        }
    }

    @Test
    void tenantFromMoveIn() throws Exception {
        world("OB");
        LoggedIn t = as(tenant);
        assertThat(titles(t)).containsExactly(FESTIVAL);
        api.get(t, "/api/v1/my-bills/" + festivalBill).andExpect(status().isOk());
        for (String hidden : List.of(earlierBill, oldBill)) {
            api.get(t, "/api/v1/my-bills/" + hidden).andExpect(status().isNotFound());
            api.get(t, "/api/v1/my-bills/" + hidden + "/pdf").andExpect(status().isNotFound());
        }
    }

    /** AC-6.2: in a payment and its receipt the tenant sees "Other dues of the flat" for the earlier charge; its title and number never leave the server. */
    @Test
    void earlierBillFoldedWithoutTitle() throws Exception {
        world("OC");
        LoggedIn t = as(tenant);
        String number = owner.queryForObject("select bill_number from bill where id = ?::uuid", String.class, earlierBill);
        String p = json(t, "/api/v1/my-payments/" + payment);
        assertThat((List<String>) JsonPath.read(p, "$.receiptAllocations[*].kind")).containsExactly("BILL", "OTHER");
        assertThat((List<String>) JsonPath.read(p, "$.receiptAllocations[*].amount")).containsExactly("200.00", "1000.00");
        assertThat((String) JsonPath.read(p, "$.receiptAllocations[0].title")).isEqualTo(FESTIVAL);
        assertThat((Object) JsonPath.read(p, "$.receiptAllocations[1].title")).isNull();
        String receipt = pdf(t, "/api/v1/my-payments/" + payment + "/receipt");
        assertThat(receipt).contains(FESTIVAL).contains("Other dues of the flat");
        String all = p + receipt + json(t, "/api/v1/my-payments") + json(t, "/api/v1/my-dues") + json(t, "/api/v1/my-bills") + json(t, "/api/v1/my-bills/" + festivalBill) + pdf(t, "/api/v1/my-bills/" + festivalBill + "/pdf");
        assertThat(all.replace("R/" + number, "")).as("the receipt has the same digits after its R/").doesNotContain(EARLIER).doesNotContain(number).doesNotContain(OLD);
        // the owners see the row with its title
        for (Member m : List.of(undated, newOwner)) {
            assertThat((List<String>) JsonPath.read(json(as(m), "/api/v1/my-payments/" + payment), "$.receiptAllocations[*].title")).containsExactly(EARLIER, FESTIVAL);
            assertThat(pdf(as(m), "/api/v1/my-payments/" + payment + "/receipt")).contains(EARLIER).doesNotContain("Other dues of the flat");
        }
    }

    /** AC-6.3: the open one-time bills with title and due date, and totals of what the person may see. */
    @Test
    void myDues() throws Exception {
        world("OD");
        reverse(payment);
        for (Member m : List.of(undated, newOwner)) {
            String d = json(as(m), "/api/v1/my-dues");
            assertThat((List<String>) JsonPath.read(d, "$.flats[0].dues[*].title")).containsExactly(EARLIER, FESTIVAL);
            assertThat(dec(d, "$.flats[0].totalDues")).isEqualByComparingTo("1500.00");
            assertThat(dec(d, "$.flats[0].overdueAmount")).isEqualByComparingTo("1000.00");
        }
        String t = json(as(tenant), "/api/v1/my-dues");
        assertThat((List<String>) JsonPath.read(t, "$.flats[0].dues[*].title")).containsExactly(FESTIVAL);
        assertThat((String) JsonPath.read(t, "$.flats[0].dues[0].billKind")).isEqualTo("ONE_TIME");
        assertThat((String) JsonPath.read(t, "$.flats[0].dues[0].dueDate")).isEqualTo("2027-02-04");
        assertThat(dec(t, "$.flats[0].totalDues")).isEqualByComparingTo("500.00");
        assertThat(t).doesNotContain(EARLIER);
    }

    /** AC-6.5: another flat, an ended link, before the date, another society: "not found", for the bill and for its PDF. */
    @Test
    void notFoundCases() throws Exception {
        world("OE");
        gone(newOwner, oldBill);
        for (Member m : List.of(undated, newOwner, tenant)) {
            gone(m, neighbourBill);
        }
        gone(neighbour, festivalBill);
        gone(neighbour, earlierBill);
        for (String bill : List.of(oldBill, earlierBill, festivalBill)) {
            gone(former, bill);
        }
        assertThat(titles(as(former))).isEmpty();
        assertThat(titles(as(neighbour))).containsExactly(FESTIVAL);
        LoggedIn n = as(newOwner);
        LoggedIn u = as(undated);
        LoggedIn t = as(tenant);
        // no resident reaches the committee's endpoints
        for (LoggedIn who : List.of(n, u, t)) {
            for (String path : List.of(ChargesApi.URL, ChargesApi.URL + "/" + festivalCharge, "/api/v1/bills?chargeId=" + festivalCharge, "/api/v1/bills/" + festivalBill)) {
                api.get(who, path).andExpect(status().isForbidden());
            }
        }
        // another society
        String foreign = festivalBill;
        society("OF", 1, "500.00", LocalDate.of(2027, 1, 22), YearMonth.of(2027, 6), OFF);
        flat = flats.get(0);
        Member stranger = BillsApiSupport.person(login, admin, "Stan Stranger", Role.OWNER);
        addOwnerSince(stranger, "2026-12-01");
        gone(stranger, foreign);
    }

    private void gone(Member m, String bill) throws Exception {
        LoggedIn who = as(m);
        api.get(who, "/api/v1/my-bills/" + bill).andExpect(status().isNotFound());
        api.get(who, "/api/v1/my-bills/" + bill + "/pdf").andExpect(status().isNotFound());
    }

    @Test
    void familyMemberRefused() throws Exception {
        world("OG");
        LoggedIn f = as(BillsApiSupport.person(login, admin, "Fay Family", Role.FAMILY_MEMBER));
        for (String path : List.of("/api/v1/my-bills", "/api/v1/my-bills/" + festivalBill, "/api/v1/my-bills/" + festivalBill + "/pdf", "/api/v1/my-dues", "/api/v1/my-payments/" + payment, ChargesApi.URL)) {
            api.get(f, path).andExpect(status().isForbidden());
        }
    }
}
