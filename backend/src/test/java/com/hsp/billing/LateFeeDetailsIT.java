package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.money.InrFormat;
import com.hsp.common.pdf.PdfText;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notification.NotificationTestSupport;
import com.hsp.people.entity.Member;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * B-052 (AC-B052.1 to .6, D-1, D-24): the late-fee details of a bill, for every kind of reader, in the API and on the PDF.
 *
 * <pre>
 *  1-Oct October bill        20-Oct one-time bill "Old levy"    1-Nov November bill    5-Nov the owner before pays October and the levy
 * 10-Nov owner "since"       15-Nov tenant moves in            20-Nov one-time bill "New levy"
 *  1-Dec December bill: a late fee for October, the old levy, November (still open) and the new levy
 * </pre>
 *
 * The owner "since" sees November, because it is still open (US-16), and the new levy; the tenant only the new levy. The rest is one sum.
 */
class LateFeeDetailsIT extends OneTimeSupport {

    private static final YearMonth OCT = YearMonth.of(2026, 10);
    private static final YearMonth NOV = YearMonth.of(2026, 11);
    private static final YearMonth DEC = YearMonth.of(2026, 12);
    private static final LocalDate DEC_1 = LocalDate.of(2026, 12, 1);

    @Autowired NotificationTestSupport nts;

    private String flat;
    private Member before;
    private Member since;
    private Member tenant;
    /** The late fee of the December bill for each late bill, by bill number, as the committee sees it. */
    private final Map<String, BigDecimal> fees = new LinkedHashMap<>();
    private String october;
    private String oldLevy;
    private String november;
    private String newLevy;
    private String december;

    @BeforeEach
    void theFlat() throws Exception {
        society("LF", 1, "1000.00", LocalDate.of(2026, 9, 30), OCT, interest("12.00", 0));
        useCharges();
        flat = flats.get(0);
        before = BillsApiSupport.person(login, admin, "Olga Owner", Role.OWNER);
        since = BillsApiSupport.person(login, admin, "Nina Owner", Role.OWNER);
        tenant = BillsApiSupport.person(login, admin, "Tara Tenant", Role.TENANT);
        owns(before, "2020-01-01");
        owner.update("update flat_link set moved_in_on = null where member_id = ?", before.getId()); // an owner without a date
        day(LocalDate.of(2026, 10, 1));
        run(OCT);
        day(LocalDate.of(2026, 10, 20));
        String old = oneTimeBill(charges.issueId(admin, ChargesApi.fixed("Old levy", "500.00", LocalDate.of(2026, 10, 25))), flat);
        day(LocalDate.of(2026, 11, 1));
        run(NOV);
        day(LocalDate.of(2026, 11, 5));
        pay(flat, "1500.00", "UPI0000LF1");
        day(LocalDate.of(2026, 11, 10));
        owns(since, "2026-11-10");
        day(LocalDate.of(2026, 11, 15));
        BillsApiSupport.addTenant(api, admin, flat, tenant, "2026-11-15");
        day(LocalDate.of(2026, 11, 20));
        String fresh = oneTimeBill(charges.issueId(admin, ChargesApi.fixed("New levy", "300.00", LocalDate.of(2026, 11, 25))), flat);
        day(DEC_1);
        run(DEC);
        december = monthly(DEC);
        october = number(monthly(OCT));
        oldLevy = number(old);
        november = number(monthly(NOV));
        newLevy = number(fresh);
        String all = json(admin, "/api/v1/bills/" + december);
        List<Map<String, Object>> rows = JsonPath.read(all, "$.lateFeeItems");
        rows.forEach(r -> fees.put((String) r.get("billNumber"), new BigDecimal(r.get("amount").toString())));
        assertThat(fees).as("the world of this test: four late bills").containsOnlyKeys(october, oldLevy, november, newLevy);
    }

    private void owns(Member m, String from) throws Exception {
        api.post(admin, "/api/v1/flats/" + flat + "/owners", "{\"person\":" + BillingApi.existing(m.getId()) + ",\"ownerSince\":\"" + from + "\",\"flatVersion\":"
                + api.flatVersion(admin, flat) + "}").andExpect(status().isCreated());
    }

    /** The monthly bill; the helper of the base class may give the one-time bill of that month. */
    private String monthly(YearMonth m) {
        return owner.queryForObject("select id::text from bill where flat_id = ?::uuid and billing_month = ? and kind = 'MONTHLY'", String.class, flat, m.atDay(1));
    }

    private String number(String billId) {
        return owner.queryForObject("select bill_number from bill where id = ?::uuid", String.class, billId);
    }

    private String json(LoggedIn who, String path) throws Exception {
        return api.get(who, path).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private String pdf(LoggedIn who, String path) throws Exception {
        return PdfText.of(api.get(who, path + "/pdf").andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray()).replaceAll("\\s+", " ");
    }

    /** A receipt number, {@code R/2026-27/000003}, holds what looks like a bill number. */
    private static String withoutReceipts(String text) {
        return text.replaceAll("R/[0-9]{4}-[0-9]{2}/[0-9]{6}", "receipt");
    }

    private String mine(Member m) throws Exception {
        return json(login.login(m, "WEB"), "/api/v1/my-bills/" + december);
    }

    /**
     * The one check for every reader: he gets a row for exactly these late bills and one sum for the others, the rows add up to the "Late fee" line, the
     * PDF shows the same rows, and nothing anywhere in the answer or on the PDF names a late bill he may not see.
     */
    private void reads(LoggedIn who, String path, String... seen) throws Exception {
        String bill = withoutReceipts(json(who, path));
        String pdf = withoutReceipts(pdf(who, path));
        assertThat(JsonPath.<List<String>>read(bill, "$.lateFeeItems[*].billNumber")).containsExactlyInAnyOrder(seen);
        BigDecimal line = new BigDecimal(JsonPath.<List<Object>>read(bill, "$.lines[?(@.source=='PENALTY')].amount").get(0).toString());
        BigDecimal sum = BigDecimal.ZERO;
        for (String n : seen) {
            BigDecimal amount = new BigDecimal(JsonPath.<List<Object>>read(bill, "$.lateFeeItems[?(@.billNumber=='" + n + "')].amount").get(0).toString());
            assertThat(amount).isEqualTo(fees.get(n));
            assertThat(JsonPath.<List<Object>>read(bill, "$.lateFeeItems[?(@.billNumber=='" + n + "')].countedTo").get(0)).isNotNull();
            assertThat(pdf).contains(n).contains(InrFormat.format(amount));
            sum = sum.add(amount);
        }
        List<String> hidden = new ArrayList<>(fees.keySet());
        hidden.removeAll(Set.of(seen));
        Object rest = JsonPath.read(bill, "$.earlierDuesAmount");
        if (hidden.isEmpty()) {
            assertThat(rest).as("no row of ₹0.00 (E-6)").isNull();
            assertThat(pdf).doesNotContain("Earlier dues of the flat");
        } else {
            BigDecimal expected = hidden.stream().map(fees::get).reduce(BigDecimal.ZERO, BigDecimal::add);
            assertThat(rest).as("money as a string with two decimals").isEqualTo(expected.toPlainString());
            assertThat(pdf).contains("How the late fee was worked out").contains("Earlier dues of the flat " + InrFormat.format(expected));
            sum = sum.add(expected);
        }
        assertThat(sum).as("the rows add up to the line").isEqualByComparingTo(line);
        for (String n : hidden) {
            String id = owner.queryForObject("select id::text from bill where bill_number = ? and society_id = ?", String.class, n, societyId());
            assertThat(bill).doesNotContain(n).doesNotContain(id);
            assertThat(pdf).doesNotContain(n);
        }
        if (hidden.contains(oldLevy)) {
            assertThat(bill + pdf).doesNotContain("Old levy");
        }
    }

    @Test
    void everyReader() throws Exception {
        String path = "/api/v1/my-bills/" + december;
        reads(admin, "/api/v1/bills/" + december, october, oldLevy, november, newLevy);
        reads(login.login(BillsApiSupport.person(login, admin, "Kim Treasurer", Role.TREASURER), "WEB"), "/api/v1/bills/" + december, october, oldLevy, november, newLevy);
        LoggedIn committee = login.login(BillsApiSupport.person(login, admin, "Mina Member", Role.COMMITTEE_MEMBER), "WEB"); // no right to see bills, as before
        api.get(committee, "/api/v1/bills/" + december).andExpect(status().isForbidden());
        api.get(committee, path).andExpect(status().isForbidden());
        reads(login.login(before, "WEB"), path, october, oldLevy, november, newLevy);
        reads(login.login(since, "WEB"), path, november, newLevy);
        reads(login.login(tenant, "WEB"), path, newLevy);

        Member family = BillsApiSupport.person(login, admin, "Fay Family", Role.FAMILY_MEMBER);
        api.get(login.login(family, "WEB"), path).andExpect(status().isForbidden());
        Member stranger = BillsApiSupport.person(login, admin, "Stan Stranger", Role.OWNER);
        LoggedIn elsewhere = login.active(Set.of(Role.SOCIETY_ADMIN, Role.OWNER));
        for (LoggedIn other : List.of(login.login(stranger, "WEB"), elsewhere)) {
            api.get(other, path).andExpect(status().isNotFound());
            api.get(other, path + "/pdf").andExpect(status().isNotFound());
        }
        api.get(elsewhere, "/api/v1/bills/" + december).andExpect(status().isNotFound());
        // the tenant moves out: nothing any more
        owner.update("update flat_link set moved_out_on = date '2026-12-01', end_reason = 'MOVED_OUT' where member_id = ?", tenant.getId());
        api.get(login.login(tenant, "WEB"), path).andExpect(status().isNotFound());
    }

    /** Nothing of the late bills is his: one row and no other, and the same as an owner "since" that day, once all is paid. */
    @Test
    void everythingIsFromBefore() throws Exception {
        owner.update("update flat_link set moved_in_on = date '2026-11-25' where member_id in (?, ?)", tenant.getId(), since.getId());
        reads(login.login(tenant, "WEB"), "/api/v1/my-bills/" + december);
        reads(login.login(since, "WEB"), "/api/v1/my-bills/" + december, november, newLevy); // both are still open (US-16)
    }

    /** Part payment, full payment with an advance, waiver: the total and the line stay, the rows still add up for everybody. */
    @Test
    void paymentsAndAWaiverChangeNoRow() throws Exception {
        String path = "/api/v1/my-bills/" + december;
        String total = JsonPath.read(mine(tenant), "$.total");
        pay(flat, "700.00", "UPI0000LF2");
        reads(login.login(tenant, "WEB"), path, newLevy);
        reads(login.login(since, "WEB"), path, november, newLevy);
        api.post(admin, "/api/v1/bills/" + december + "/waive-late-fee", "{\"reason\":\"Committee decision\"}").andExpect(status().isOk());
        reads(login.login(tenant, "WEB"), path, newLevy);
        assertThat(JsonPath.<String>read(mine(tenant), "$.lateFeeWaiver.amount")).isEqualTo(fees.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add).toPlainString());
        pay(flat, "5000.00", "UPI0000LF3"); // everything and an advance
        reads(login.login(tenant, "WEB"), path, newLevy);
        reads(login.login(since, "WEB"), path, november, newLevy); // November: paid since his date (US-16)
        reads(login.login(before, "WEB"), path, october, oldLevy, november, newLevy);
        assertThat(JsonPath.<String>read(mine(tenant), "$.total")).isEqualTo(total);
        assertThat(JsonPath.<String>read(mine(tenant), "$.settlement.outstanding")).isEqualTo("0.00");
    }

    /** A bill without a late fee has neither rows nor a sum; a fixed fee is folded in the same way. */
    @Test
    void withoutAFeeAndWithAFixedOne() throws Exception {
        String levy = owner.queryForObject("select id::text from bill where bill_number = ? and society_id = ?", String.class, newLevy, societyId());
        for (String bill : List.of(json(login.login(tenant, "WEB"), "/api/v1/my-bills/" + levy), json(admin, "/api/v1/bills/" + levy))) {
            assertThat(JsonPath.<List<Object>>read(bill, "$.lateFeeItems")).isEmpty();
            assertThat(JsonPath.<Object>read(bill, "$.earlierDuesAmount")).isNull();
        }
        settings(OCT, fixed("50.00", 0), null);
        day(LocalDate.of(2027, 1, 1));
        run(YearMonth.of(2027, 1));
        day(LocalDate.of(2027, 2, 1));
        run(YearMonth.of(2027, 2)); // January was made with the fixed fee
        String feb = monthly(YearMonth.of(2027, 2));
        fees.clear();
        List<Map<String, Object>> rows = JsonPath.read(json(admin, "/api/v1/bills/" + feb), "$.lateFeeItems");
        rows.forEach(r -> fees.put((String) r.get("billNumber"), new BigDecimal(r.get("amount").toString())));
        String jan = number(monthly(YearMonth.of(2027, 1)));
        assertThat(fees).containsEntry(jan, new BigDecimal("50.00")).containsKeys(november, newLevy);
        reads(login.login(tenant, "WEB"), "/api/v1/my-bills/" + feb, newLevy, number(december), jan);
        reads(login.login(since, "WEB"), "/api/v1/my-bills/" + feb, november, newLevy, number(december), jan);
    }

    /** The other ways that speak of the bill name no late bill: list, dues, payments and receipt, and every message. */
    @Test
    void theOtherWaysNameNoHiddenBill() throws Exception {
        String payment = pay(flat, "5000.00", "UPI0000LF4");
        nts.process(societyId());
        LoggedIn t = login.login(tenant, "WEB");
        StringBuilder all = new StringBuilder();
        for (String path : List.of("/api/v1/my-bills", "/api/v1/my-dues", "/api/v1/my-payments", "/api/v1/my-payments/" + payment, "/api/v1/me/inbox-items")) {
            all.append(json(t, path));
        }
        all.append(PdfText.of(api.get(t, "/api/v1/my-payments/" + payment + "/receipt").andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray()));
        nts.deliveriesOf(tenant.getId()).forEach(d -> all.append(d));
        assertThat(nts.inboxOf(tenant.getId())).as("he has messages").isNotEmpty();
        String words = withoutReceipts(all.toString());
        assertThat(words).contains(newLevy).doesNotContain(october).doesNotContain(oldLevy).doesNotContain(november).doesNotContain("Old levy");
    }
}
