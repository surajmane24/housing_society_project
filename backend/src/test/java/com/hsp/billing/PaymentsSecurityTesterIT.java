package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.pdf.PdfSafety;
import com.hsp.common.pdf.PdfText;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * F-005 security tester (design 11): what a new owner, a former owner, a tenant and a person who is both can see, through lists, details,
 * receipts and PDFs; the Idempotency-Key across people and societies; the same request at the same moment; numbers in every decimal of a
 * request; hostile free text in documents; logs and audit rows. Everything goes through the real API; the table owner only checks.
 */
@ExtendWith(OutputCaptureExtension.class)
class PaymentsSecurityTesterIT extends ResidentWorldSupport {

    // ---------------------------------------------------------------- helpers

    /** A JSON string literal with every quote, backslash and control character escaped (the tests send raw hostile text). */
    static String js(String v) {
        if (v == null) {
            return "null";
        }
        StringBuilder b = new StringBuilder("\"");
        for (char c : v.toCharArray()) {
            if (c == '"' || c == '\\') {
                b.append('\\').append(c);
            } else if (c < 0x20 || c == 0x7f || c == 0x85 || c == 0x2028 || c == 0x2029 || (c >= 0x200B && c <= 0x200F) || (c >= 0x202A && c <= 0x202E) || (c >= 0x2066 && c <= 0x2069)) {
                b.append(String.format("\\u%04x", (int) c));
            } else {
                b.append(c);
            }
        }
        return b.append('"').toString();
    }

    static String jform(String flat, String amount, String mode, String receivedOn, String reference, String chequeNumber, String chequeDate, String bank, String payer, String remark) {
        return "{\"flatId\":\"" + flat + "\",\"amount\":\"" + amount + "\",\"mode\":\"" + mode + "\",\"receivedOn\":\"" + receivedOn + "\",\"reference\":" + js(reference) + ",\"chequeNumber\":" + js(chequeNumber)
                + ",\"chequeDate\":" + js(chequeDate) + ",\"bankName\":" + js(bank) + ",\"receivedFrom\":" + js(payer) + ",\"remark\":" + js(remark) + ",\"confirmDuplicateReference\":false}";
    }

    /** A UPI payment dated 30-Nov-2026, the day the tests of this class start on. */
    static String upi(String flat, String amount, String reference) {
        return jform(flat, amount, "UPI", "2026-11-30", reference, null, null, null, "Asha Patil", null);
    }

    /** The bill number as its own text: the receipt number "R/2026-27/000001" ends in the same characters as the bill number "2026-27/000001". */
    static String billNumberOnly(String billNumber) {
        return "(?<![A-Za-z0-9/])" + java.util.regex.Pattern.quote(billNumber);
    }

    String body(MvcResult r) throws Exception {
        return r.getResponse().getContentAsString();
    }

    MvcResult call(LoggedIn who, String path) throws Exception {
        return api.get(who, path).andReturn();
    }

    int code(LoggedIn who, String path) throws Exception {
        return call(who, path).getResponse().getStatus();
    }

    List<String> ids(String page) {
        return JsonPath.read(page, "$.items[*].id");
    }

    /** One flat, opening dues of 1,500.00 as on 30-Nov, December billed, a tenant moving in on 20-Dec, a payment of 6,000.00 on 22-Dec that pays the opening dues, December and leaves an advance. */
    String payment6000;
    Member tenantOnly;

    void worldWithOpeningAndAdvance(String wing) throws Exception {
        society(wing, 1, "3837.50", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), interest("12.00", 0));
        flat = flats.get(0);
        api.put(admin, "/api/v1/opening-balances", "{\"asOn\":\"2026-11-30\",\"setupVersion\":null,\"rows\":[{\"flatId\":\"" + flat + "\",\"owes\":\"1500.00\",\"advance\":null,\"version\":null}]}")
                .andExpect(status().isOk());
        tenantOnly = BillsApiSupport.person(login, admin, "Tara Tenant", Role.TENANT);
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
        day(LocalDate.of(2026, 12, 20));
        BillsApiSupport.addTenant(api, admin, flat, tenantOnly, "2026-12-20");
        day(LocalDate.of(2026, 12, 22));
        payment6000 = pay(flat, "6000.00", "UPI60000001");
    }

    // ---------------------------------------------------------------- SEC-1: a tenant and the payment of the flat

    /** Design 7.2: a tenant sees no opening dues and no advance, and not the bills dated before the move-in (AC-15.2, Q13). SEC-1 (JSON). */
    @Test
    void aTenantSeesNoOpeningDuesNoAdvanceAndNoOlderBillInAPaymentOfTheFlat() throws Exception {
        worldWithOpeningAndAdvance("SA");
        String decNumber = JsonPath.read(bill(flat, YearMonth.of(2026, 12)), "$.billNumber");
        LoggedIn t = as(tenantOnly);
        // what the committee sees, for the comparison
        String committee = body(call(admin, "/api/v1/payments/" + payment6000));
        assertThat(JsonPath.<List<String>>read(committee, "$.receiptAllocations[*].kind")).contains("OPENING", "BILL", "ADVANCE");
        // the tenant sees this payment (received on or after the move-in)
        String mine = body(call(t, "/api/v1/my-payments/" + payment6000));
        List<String> kinds = JsonPath.read(mine, "$.receiptAllocations[*].kind");
        assertThat(kinds).as("a tenant must not see opening dues or advance in the use of a payment: %s", mine).doesNotContain("OPENING", "ADVANCE");
        assertThat(mine).as("a bill dated before the move-in is not his").doesNotContainPattern(billNumberOnly(decNumber));
    }

    /** SEC-1 (PDF): the receipt of the same payment says the same. */
    @Test
    void aTenantsReceiptPdfShowsNoOpeningDuesNoAdvanceAndNoOlderBill() throws Exception {
        worldWithOpeningAndAdvance("SR");
        String decNumber = JsonPath.read(bill(flat, YearMonth.of(2026, 12)), "$.billNumber");
        LoggedIn t = as(tenantOnly);
        byte[] pdf = call(t, "/api/v1/my-payments/" + payment6000 + "/receipt").getResponse().getContentAsByteArray();
        String text = PdfText.of(pdf);
        assertThat(text).doesNotContainPattern(billNumberOnly(decNumber)).doesNotContainIgnoringCase("opening").doesNotContainIgnoringCase("advance");
    }

    /** Manager ruling 2 (AC-15.4): everything the tenant may not see is ONE row "Other dues of the flat"; the rows add up to the payment. */
    @Test
    void aTenantsRowsFoldIntoOneOtherRowThatAddsUpToThePayment() throws Exception {
        worldWithOpeningAndAdvance("SD");
        String mine = body(call(as(tenantOnly), "/api/v1/my-payments/" + payment6000));
        assertThat(JsonPath.<List<String>>read(mine, "$.receiptAllocations[*].kind")).containsExactly("OTHER");
        assertThat(JsonPath.<List<String>>read(mine, "$.receiptAllocations[*].amount").stream().map(Object::toString).toList()).containsExactly("6000.00");
        assertThat(JsonPath.<Object>read(mine, "$.receiptAllocations[0].billNumber")).isNull();
        assertThat(JsonPath.<Object>read(mine, "$.receiptAllocations[0].billingMonth")).isNull();
        assertThat(JsonPath.<Object>read(mine, "$.receiptAllocations[0].dueDate")).isNull();
        assertThat(JsonPath.<Object>read(mine, "$.receiptAllocations[0].duesBefore")).isNull();
        String pdf = PdfText.of(call(as(tenantOnly), "/api/v1/my-payments/" + payment6000 + "/receipt").getResponse().getContentAsByteArray());
        assertThat(pdf).contains("Other dues of the flat").contains("6,000.00");
    }

    /** An owner of the same flat sees the rows unchanged, and the committee sees every row in the JSON and the PDF. */
    @Test
    void anOwnerAndTheCommitteeStillSeeEveryRow() throws Exception {
        worldWithOpeningAndAdvance("SE");
        String decNumber = JsonPath.read(bill(flat, YearMonth.of(2026, 12)), "$.billNumber");
        Member ownerOfFlat = BillsApiSupport.person(login, admin, "Omar Owner", Role.OWNER);
        BillsApiSupport.addOwner(api, admin, flat, ownerOfFlat);
        String committee = body(call(admin, "/api/v1/payments/" + payment6000));
        String owned = body(call(as(ownerOfFlat), "/api/v1/my-payments/" + payment6000));
        assertThat(JsonPath.<List<String>>read(owned, "$.receiptAllocations[*].kind")).containsExactly("OPENING", "BILL", "ADVANCE");
        assertThat(JsonPath.<Object>read(owned, "$.receiptAllocations")).isEqualTo(JsonPath.<Object>read(committee, "$.receiptAllocations"));
        String ownerPdf = PdfText.of(call(as(ownerOfFlat), "/api/v1/my-payments/" + payment6000 + "/receipt").getResponse().getContentAsByteArray());
        String committeePdf = PdfText.of(call(admin, "/api/v1/payments/" + payment6000 + "/receipt").getResponse().getContentAsByteArray());
        for (String text : List.of(ownerPdf, committeePdf)) {
            assertThat(text).containsPattern(billNumberOnly(decNumber)).contains("Dues before").contains("Advance").doesNotContain("Other dues of the flat");
        }
    }

    /** AC-16.1 regression: a new owner "since S" sees no OTHER row for a live payment received on or after S. */
    @Test
    void aNewOwnerSinceTheDayOfThePaymentSeesNoOtherRow() throws Exception {
        worldWithOpeningAndAdvance("SF");
        Member newer = BillsApiSupport.person(login, admin, "Nina Newowner", Role.OWNER);
        addOwnerSince(newer, "2026-12-22");
        String mine = body(call(as(newer), "/api/v1/my-payments/" + payment6000));
        assertThat(JsonPath.<List<String>>read(mine, "$.receiptAllocations[*].kind")).containsExactly("OPENING", "BILL", "ADVANCE");
    }

    @Test
    void aTenantsDuesHaveNoAdvanceAndNoOpeningAndAreNotDerivable() throws Exception {
        worldWithOpeningAndAdvance("SB");
        LoggedIn t = as(tenantOnly);
        String dues = body(call(t, "/api/v1/my-dues"));
        assertThat(JsonPath.<java.util.Map<String, Object>>read(dues, "$.flats[0]").get("advance")).isNull();
        assertThat(JsonPath.<java.util.Map<String, Object>>read(dues, "$.flats[0]").get("openingOutstanding")).isNull();
        assertThat(String.valueOf(JsonPath.<java.util.Map<String, Object>>read(dues, "$.flats[0]").get("bills"))).doesNotContain("OPENING");
        // the bill list of the tenant: December (dated 1-Dec, before the move-in) is not there and its id is 404 with PDF
        String dec = billId(flat, YearMonth.of(2026, 12));
        assertThat(ids(body(call(t, "/api/v1/my-bills")))).doesNotContain(dec);
        assertThat(code(t, "/api/v1/my-bills/" + dec)).isEqualTo(404);
        assertThat(code(t, "/api/v1/my-bills/" + dec + "/pdf")).isEqualTo(404);
    }

    // ---------------------------------------------------------------- SEC-2: former owner, former tenant, deactivated person

    @Test
    void aFormerOwnerAndAFormerTenantSeeNothingOfTheFlatAnyMore() throws Exception {
        residentWorld("SC");
        Member oldOwner = BillsApiSupport.person(login, admin, "Olga Oldowner", Role.OWNER);
        BillsApiSupport.addOwner(api, admin, flat, oldOwner);
        LoggedIn before = as(oldOwner);
        assertThat(code(before, "/api/v1/my-payments/" + payA)).isEqualTo(200); // he saw it while he owned the flat
        owner.update("update flat_link set moved_out_on = date '2027-02-01', end_reason = 'MOVED_OUT' where member_id = ? and relation = 'OWNER'", oldOwner.getId());
        owner.update("update flat_link set moved_out_on = date '2027-02-01', end_reason = 'MOVED_OUT' where member_id = ? and relation = 'TENANT'", tenant.getId());
        for (Member m : List.of(oldOwner, tenant)) {
            LoggedIn gone = as(m);
            assertThat(JsonPath.<Integer>read(body(call(gone, "/api/v1/my-bills")), "$.totalItems")).isZero();
            assertThat(JsonPath.<Integer>read(body(call(gone, "/api/v1/my-payments")), "$.totalItems")).isZero();
            assertThat(JsonPath.<Integer>read(body(call(gone, "/api/v1/my-payments?flatId=" + flat)), "$.totalItems")).isZero();
            assertThat(JsonPath.<Integer>read(body(call(gone, "/api/v1/my-bills?flatId=" + flat)), "$.totalItems")).isZero();
            assertThat(JsonPath.<List<Object>>read(body(call(gone, "/api/v1/my-dues")), "$.flats")).isEmpty();
            for (String p : List.of(payA, payB, payC, payD)) {
                assertThat(code(gone, "/api/v1/my-payments/" + p)).isEqualTo(404);
                assertThat(code(gone, "/api/v1/my-payments/" + p + "/receipt")).isEqualTo(404);
            }
            for (YearMonth month : List.of(YearMonth.of(2026, 12), YearMonth.of(2027, 1), YearMonth.of(2027, 2))) {
                String id = billId(flat, month);
                assertThat(code(gone, "/api/v1/my-bills/" + id)).isEqualTo(404);
                assertThat(code(gone, "/api/v1/my-bills/" + id + "/pdf")).isEqualTo(404);
            }
        }
    }

    @Test
    void aDeactivatedPersonIsRefusedEverywhereOldTokensToo() throws Exception {
        residentWorld("SD");
        LoggedIn n = as(newOwner);
        assertThat(code(n, "/api/v1/my-dues")).isEqualTo(200);
        owner.update("update society_member set status = 'DEACTIVATED' where id = ?", newOwner.getId());
        for (String p : List.of("/api/v1/my-dues", "/api/v1/my-bills", "/api/v1/my-payments", "/api/v1/my-payments/" + payD, "/api/v1/my-payments/" + payD + "/receipt",
                "/api/v1/my-bills/" + billId(flat, YearMonth.of(2027, 2)) + "/pdf")) {
            assertThat(code(n, p)).as(p).isIn(401, 403);
        }
    }

    // ---------------------------------------------------------------- SEC-3: owner and tenant of the same flat; owner of one flat, tenant of another

    @Test
    void aPersonWhoIsOwnerAndTenantOfTheSameFlatSeesTheUnionAndNotMore() throws Exception {
        residentWorld("SE");
        // the new owner (since 10-Jan) also rents the same flat since 15-Jan: the union of both windows is the owner's window plus nothing
        int added = api.post(admin, "/api/v1/flats/" + flat + "/tenancy", "{\"tenants\":[" + BillingApi.existing(newOwner.getId()) + "],\"primaryIndex\":0,\"movedInOn\":\"2027-01-15\",\"flatVersion\":"
                + api.flatVersion(admin, flat) + "}").andReturn().getResponse().getStatus();
        if (added != 201) {
            // the flat rules refuse an owner as tenant of his own flat: nothing to combine, and nothing leaked
            assertThat(added).isBetween(400, 409);
            return;
        }
        LoggedIn n = as(newOwner);
        List<String> seen = ids(body(call(n, "/api/v1/my-bills")));
        assertThat(seen).containsExactlyInAnyOrder(billId(flat, YearMonth.of(2027, 1)), billId(flat, YearMonth.of(2027, 2)));
        assertThat(code(n, "/api/v1/my-bills/" + billId(flat, YearMonth.of(2026, 12)))).isEqualTo(404);
        assertThat(code(n, "/api/v1/my-payments/" + payB)).isEqualTo(404);
        String dues = body(call(n, "/api/v1/my-dues"));
        assertThat(JsonPath.<List<Object>>read(dues, "$.flats")).hasSize(1);
        assertThat(JsonPath.<String>read(dues, "$.flats[0].relation")).isEqualTo("OWNER");
    }

    @Test
    void aPersonWhoOwnsOneFlatAndRentsAnotherSeesEachFlatByItsOwnRule() throws Exception {
        society("SF", 2, "3837.50", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), interest("12.00", 0));
        String flatOwned = flats.get(0);
        String flatRented = flats.get(1);
        Member both = BillsApiSupport.person(login, admin, "Bina Both", Role.OWNER);
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
        BillsApiSupport.addOwner(api, admin, flatOwned, both); // owner since 2018
        day(LocalDate.of(2026, 12, 20));
        BillsApiSupport.addTenant(api, admin, flatRented, both, "2026-12-20");
        day(LocalDate.of(2026, 12, 22));
        String payOwned = pay(flatOwned, "100.00", "UPIBOTH0001");
        String payRented = pay(flatRented, "100.00", "UPIBOTH0002");
        LoggedIn b = as(both);
        String dues = body(call(b, "/api/v1/my-dues"));
        assertThat(JsonPath.<List<Object>>read(dues, "$.flats")).hasSize(2);
        // December of the rented flat is dated before the move-in: not seen; December of the owned flat is seen
        assertThat(code(b, "/api/v1/my-bills/" + billId(flatOwned, YearMonth.of(2026, 12)))).isEqualTo(200);
        assertThat(code(b, "/api/v1/my-bills/" + billId(flatRented, YearMonth.of(2026, 12)))).isEqualTo(404);
        assertThat(code(b, "/api/v1/my-payments/" + payOwned)).isEqualTo(200);
        assertThat(code(b, "/api/v1/my-payments/" + payRented)).isEqualTo(200);
        List<Object> advance = JsonPath.read(dues, "$.flats[?(@.relation == 'TENANT')].advance");
        assertThat(advance).hasSize(1);
        assertThat(advance.get(0)).isNull();
    }

    // ---------------------------------------------------------------- SEC-4: the new owner and the PDFs, ids and the sum of earlier payments

    @Test
    void aNewOwnerGetsNothingOfTheEarlierPaymentsInTheBillPdfOrTheBillDetails() throws Exception {
        residentWorld("SG");
        String receiptB = owner.queryForObject("select receipt_number from payment where id = ?::uuid", String.class, payB);
        String receiptA = owner.queryForObject("select receipt_number from payment where id = ?::uuid", String.class, payA);
        String jan = billId(flat, YearMonth.of(2027, 1));
        LoggedIn n = as(newOwner);
        String details = body(call(n, "/api/v1/my-bills/" + jan));
        for (String secret : new String[] {payB, receiptB, "2027-01-05", payA, receiptA}) {
            assertThat(details).as("bill details of the new owner must not hold %s", secret).doesNotContain(secret);
        }
        MvcResult pdfCall = call(n, "/api/v1/my-bills/" + jan + "/pdf");
        assertThat(pdfCall.getResponse().getStatus()).isEqualTo(200);
        String text = PdfText.of(pdfCall.getResponse().getContentAsByteArray());
        assertThat(text).doesNotContain(receiptB).doesNotContain(receiptA).doesNotContain("05-Jan-2027");
        // ids of earlier payments and the first bill: not found, in every form
        for (String p : List.of(payA, payB)) {
            assertThat(code(n, "/api/v1/my-payments/" + p)).isEqualTo(404);
            assertThat(code(n, "/api/v1/my-payments/" + p + "/receipt")).isEqualTo(404);
            assertThat(code(n, "/api/v1/payments/" + p)).isEqualTo(403);
            assertThat(code(n, "/api/v1/payments/" + p + "/receipt")).isEqualTo(403);
        }
        String dec = billId(flat, YearMonth.of(2026, 12));
        assertThat(code(n, "/api/v1/my-bills/" + dec)).isEqualTo(404);
        assertThat(code(n, "/api/v1/my-bills/" + dec + "/pdf")).isEqualTo(404);
        assertThat(code(n, "/api/v1/bills/" + dec + "/pdf")).isEqualTo(403);
        // paging and the filter do not bring it back
        assertThat(ids(body(call(n, "/api/v1/my-bills?size=1&page=0"))).size() + ids(body(call(n, "/api/v1/my-bills?size=1&page=1"))).size() + ids(body(call(n, "/api/v1/my-bills?size=1&page=2"))).size())
                .isEqualTo(2);
        assertThat(JsonPath.<Integer>read(body(call(n, "/api/v1/my-bills?size=100&sort=billingMonth,asc")), "$.totalItems")).isEqualTo(2);
        // payments with the id of the old payment inside the details of a visible payment: the new owner's payment lists only what it paid
        String c = body(call(n, "/api/v1/my-payments/" + payC));
        assertThat(c).doesNotContain(payA).doesNotContain(payB);
    }

    @Test
    void anOpenOldBillOfThePreviousOwnerIsSeenButNotTheReceiptsOfHisPayments() throws Exception {
        residentWorld("SH");
        String jan = billId(flat, YearMonth.of(2027, 1));
        reverse(payD);
        reverse(payC); // January open again: 2,837.50 to pay, only payment B (before the new owner) is still on it
        LoggedIn n = as(newOwner);
        String details = body(call(n, "/api/v1/my-bills/" + jan));
        String receiptB = owner.queryForObject("select receipt_number from payment where id = ?::uuid", String.class, payB);
        assertThat(details).doesNotContain(receiptB).doesNotContain(payB).doesNotContain("2027-01-05");
        assertThat(new java.math.BigDecimal(JsonPath.read(details, "$.settlement.earlierPayments").toString())).isEqualByComparingTo("1000.00");
        assertThat(JsonPath.<List<Object>>read(details, "$.settlement.allocations")).isEmpty();
        assertThat(details).doesNotContain("lateFeesElsewhere\":[{").doesNotContain("currentUse\":[{");
        assertThat(JsonPath.<Object>read(details, "$.settlement.earlierPayments")).isNotNull();
    }

    // ---------------------------------------------------------------- SEC-5: committee endpoints and the overdue filter

    @Test
    void residentsAndOtherSocietiesAndJunkValuesOfTheOverdueFilter() throws Exception {
        residentWorld("SI");
        LoggedIn n = as(newOwner);
        LoggedIn t = as(tenant);
        for (String p : List.of("/api/v1/bills?overdue=true", "/api/v1/bills?overdue=false", "/api/v1/bills?overdue=true&paymentStatus=PAID", "/api/v1/dues", "/api/v1/payments",
                "/api/v1/flat-accounts/" + flat, "/api/v1/opening-balances", "/api/v1/payments?flatId=" + flat)) {
            assertThat(code(n, p)).as("owner " + p).isEqualTo(403);
            assertThat(code(t, p)).as("tenant " + p).isEqualTo(403);
        }
        assertThat(mvc.perform(MockMvcRequestBuilders.get("/api/v1/bills?overdue=true")).andReturn().getResponse().getStatus()).isEqualTo(401);
        // the committee of ANOTHER society sees nothing of this flat, also with the filter
        LoggedIn other = login.active(Set.of(Role.SOCIETY_ADMIN));
        assertThat(JsonPath.<Integer>read(body(call(other, "/api/v1/bills?overdue=true")), "$.totalItems")).isZero();
        assertThat(JsonPath.<Integer>read(body(call(other, "/api/v1/bills?flatId=" + flat)), "$.totalItems")).isZero();
        assertThat(code(other, "/api/v1/flat-accounts/" + flat)).isEqualTo(404);
        assertThat(code(other, "/api/v1/payments/" + payD)).isEqualTo(404);
        assertThat(code(other, "/api/v1/payments/" + payD + "/receipt")).isEqualTo(404);
        assertThat(code(other, "/api/v1/bills/" + billId(flat, YearMonth.of(2027, 2)) + "/pdf")).isEqualTo(404);
        assertThat(JsonPath.<Integer>read(body(call(other, "/api/v1/payments?flatId=" + flat)), "$.totalItems")).isZero();
        // junk values: a clear 400, never 500, and the value is not repeated
        for (String junk : List.of("abc", "maybe", "%27%20or%201%3D1--", "true,true", "%00")) {
            MvcResult r = call(admin, "/api/v1/bills?overdue=" + junk);
            assertThat(r.getResponse().getStatus()).as("overdue=" + junk).isBetween(400, 499);
            assertThat(body(r)).doesNotContain("or 1=1");
        }
        // with the filter the committee sees only overdue and the list stays inside the society
        String page = body(call(admin, "/api/v1/bills?overdue=true"));
        assertThat(JsonPath.<List<Boolean>>read(page, "$.items[*].overdue")).allMatch(b -> b);
        // a resident cannot use the committee's filter on his own list: it is ignored or refused, but never widens the list
        MvcResult mine = call(n, "/api/v1/my-bills?overdue=false&flatId=" + UUID.randomUUID());
        assertThat(JsonPath.<Integer>read(body(mine), "$.totalItems")).isZero();
    }

    // ---------------------------------------------------------------- SEC-6: Idempotency-Key

    @Test
    void theKeyOfOnePersonOrSocietyNeverShowsAnotherPaymentAndAResidentCannotReplayIt() throws Exception {
        society("SJ", 1, "3837.50", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), null);
        String key = UUID.randomUUID().toString();
        String form = upi(flat = flats.get(0), "250.00", "UPIKEY000001");
        String id = PaymentsApi.read(api.pay(admin, key, form).andExpect(status().isCreated()), "$.payment.id");
        String number = owner.queryForObject("select receipt_number from payment where id = ?::uuid", String.class, id);
        // a resident of the same society replays the key and the body: 403, nothing about the payment
        Member res = BillsApiSupport.person(login, admin, "Rita Resident", Role.OWNER);
        BillsApiSupport.addOwner(api, admin, flat, res);
        MvcResult asResident = api.pay(as(res), key, form).andReturn();
        assertThat(asResident.getResponse().getStatus()).isEqualTo(403);
        assertThat(body(asResident)).doesNotContain(id).doesNotContain(number);
        // a committee person of ANOTHER society replays the key with the flat id of this society: validation error about the flat, no payment, no receipt number
        LoggedIn other = login.active(Set.of(Role.SOCIETY_ADMIN, Role.TREASURER));
        MvcResult foreign = api.pay(other, key, form).andReturn();
        assertThat(foreign.getResponse().getStatus()).isEqualTo(400);
        assertThat(body(foreign)).doesNotContain(id).doesNotContain(number).doesNotContain("SJ-1").contains("flatId");
        // the same key with that society's own flat is a new payment of its own
        String otherFlat = api.flat(other, api.wing(other, "SK"), "1");
        MvcResult own = api.pay(other, key, upi(otherFlat, "250.00", "UPIKEY000001")).andReturn();
        assertThat(own.getResponse().getStatus()).isEqualTo(201);
        assertThat(JsonPath.<String>read(body(own), "$.payment.id")).isNotEqualTo(id);
        // a second committee person of the first society with the same key: 409, the body names only the receipt and payment of this society
        LoggedIn treasurer = login.login(login.member(admin.society(), Set.of(Role.TREASURER), MemberStatus.ACTIVE), "WEB");
        MvcResult second = api.pay(treasurer, key, form).andReturn();
        assertThat(second.getResponse().getStatus()).isEqualTo(409);
        // other flat, other amount, other mode under the same key by the same person: 409, and the saved payment is unchanged
        for (String changed : List.of(upi(flat, "251.00", "UPIKEY000001"), upi(flat, "250.00", "UPIKEY000002"))) {
            assertThat(api.pay(admin, key, changed).andReturn().getResponse().getStatus()).isEqualTo(409);
        }
        assertThat(owner.queryForObject("select count(*) from payment where society_id = ?", Integer.class, admin.society().getId())).isEqualTo(1);
        assertThat(owner.queryForObject("select amount::text from payment where id = ?::uuid", String.class, id)).isEqualTo("250.00");
        // the same body again after the payment was reversed: still the same payment (200), nothing new is booked
        api.post(admin, "/api/v1/payments/" + id + "/reverse", "{\"kind\":\"ENTERED_BY_MISTAKE\",\"reason\":\"Entered twice\",\"version\":0}").andExpect(status().isOk());
        MvcResult again = api.pay(admin, key, form).andReturn();
        assertThat(again.getResponse().getStatus()).isEqualTo(200);
        assertThat(owner.queryForObject("select count(*) from payment where society_id = ?", Integer.class, admin.society().getId())).isEqualTo(1);
    }

    // ---------------------------------------------------------------- SEC-7: the same request at the same moment (8 at once)

    <T> List<T> together(int n, Callable<T> job) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(n);
        try {
            CountDownLatch go = new CountDownLatch(1);
            List<Future<T>> fs = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                fs.add(pool.submit(() -> {
                    go.await();
                    return job.call();
                }));
            }
            go.countDown();
            List<T> out = new ArrayList<>();
            for (Future<T> f : fs) {
                out.add(f.get());
            }
            return out;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void eightReversalsEightWaiversAndEightSameFormsAtOnceChangeTheBooksOnce() throws Exception {
        society("SL", 1, "3837.50", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), interest("12.00", 0));
        flat = flats.get(0);
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
        day(LocalDate.of(2027, 1, 1));
        run(YearMonth.of(2027, 1));
        day(LocalDate.of(2027, 1, 3));
        // same form eight times, one key
        String key = UUID.randomUUID().toString();
        String form = PaymentsApi.form(flat, "500.00", "UPI", LocalDate.of(2027, 1, 3), "UPICONC00001", null, null, null, "Asha Patil", null);
        List<Integer> saves = together(8, () -> api.pay(admin, key, form).andReturn().getResponse().getStatus());
        assertThat(saves.stream().filter(s -> s == 201).count()).as("%s", saves).isEqualTo(1);
        assertThat(saves.stream().filter(s -> s == 200).count()).as("%s", saves).isEqualTo(7);
        assertThat(owner.queryForObject("select count(*) from payment where society_id = ?", Integer.class, admin.society().getId())).isEqualTo(1);
        String id = owner.queryForObject("select id::text from payment where society_id = ?", String.class, admin.society().getId());
        // eight reversals of that payment, same version
        // the others: it is reversed already, or (F-012.1 A-11) three wait for the lock of the statement lines and the next one is refused at once
        Callable<String> reverse = () -> {
            var r = api.post(admin, "/api/v1/payments/" + id + "/reverse", "{\"kind\":\"PAYMENT_FAILED\",\"reason\":\"Cheque bounced\",\"version\":0}").andReturn().getResponse();
            String code = r.getStatus() == 200 ? "" : " " + JsonPath.read(r.getContentAsString(), "$.code");
            return r.getStatus() + code + (r.getStatus() == 429 ? " " + JsonPath.read(r.getContentAsString(), "$.limit") : "");
        };
        List<String> reversals = together(8, reverse);
        assertThat(reversals.stream().filter("200"::equals).count()).as("%s", reversals).isEqualTo(1);
        assertThat(reversals.stream().filter(s -> !s.equals("200"))).as("%s", reversals).hasSize(7)
                .allMatch(List.of("409 PAYMENT_ALREADY_REVERSED", "409 BILLING_BUSY", "429 RATE_LIMITED society-busy")::contains);
        assertThat(reverse.call()).as("the next press").isEqualTo("409 PAYMENT_ALREADY_REVERSED");
        assertThat(owner.queryForObject("select count(*) from audit_log where action = 'PAYMENT_REVERSED' and society_id = ?", Integer.class, admin.society().getId())).isEqualTo(1);
        assertThat(owner.queryForObject("select coalesce(sum(remaining), 0) from flat_credit where flat_id = ?::uuid and voided_at is null", java.math.BigDecimal.class, flat))
                .isEqualByComparingTo("0.00");
        // eight waivers of the late fee of the January bill
        String jan = billId(flat, YearMonth.of(2027, 1));
        List<Integer> waivers = together(8, () -> api.post(admin, "/api/v1/bills/" + jan + "/waive-late-fee", "{\"reason\":\"Committee decision\"}").andReturn().getResponse().getStatus());
        assertThat(waivers.stream().filter(s -> s == 200).count()).as("%s", waivers).isEqualTo(1);
        assertThat(waivers.stream().filter(s -> s >= 500).count()).as("%s", waivers).isZero();
        assertThat(owner.queryForObject("select count(*) from late_fee_waiver where bill_id = ?::uuid", Integer.class, jan)).isEqualTo(1);
        assertThat(owner.queryForObject("select count(*) from audit_log where action = 'LATE_FEE_WAIVED' and society_id = ?", Integer.class, admin.society().getId())).isEqualTo(1);
        // the ledger agrees: dues of the flat = the sum over its open dues; no negative outstanding anywhere
        assertThat(owner.queryForObject("select count(*) from flat_due where flat_id = ?::uuid and outstanding < 0", Integer.class, flat)).isZero();
        assertThat(owner.queryForObject("select count(*) from flat_credit where flat_id = ?::uuid and remaining < 0", Integer.class, flat)).isZero();
    }

    // ---------------------------------------------------------------- SEC-8: numbers in every decimal of a request

    private int send(String method, String path, String body, LoggedIn who) throws Exception {
        var b = "PUT".equals(method) ? MockMvcRequestBuilders.put(path) : MockMvcRequestBuilders.post(path);
        MvcResult r = mvc.perform(b.header("Authorization", who.bearer()).header("Idempotency-Key", UUID.randomUUID().toString()).contentType("application/json").content(body)).andReturn();
        lastBody = r.getResponse().getContentAsString();
        return r.getResponse().getStatus();
    }

    String lastBody;

    @Test
    void everyDecimalOfEveryRequestRefusesExponentsAndTheAnswerEchoesNothing() throws Exception {
        society("SM", 1, "3837.50", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), null);
        flat = flats.get(0);
        String head = api.head(admin, "Water", "FIXED_PER_FLAT", "ALL_FLATS", 2, "5.00", null, null);
        long hv = api.headVersion(admin, head);
        long sv = ((Number) JsonPath.read(body(call(admin, "/api/v1/billing-settings")), "$.version")).longValue();
        String[] hostile = {"\"1e2\"", "\"1E2\"", "1e2", "1E2", "\"1e-2\"", "1e+2", "\"1E+400\"", "\"0.5e1\"", "\"1e999999999\"", "1e999999999", "\"SENTINELtext\"", "\"NaN\"", "\"Infinity\"", "\"0x10\"", "\"1_0\""};
        for (String h : hostile) {
            // payment and preview amount
            assertThat(send("POST", "/api/v1/payments", upi(flat, "1", "UPISEC000001").replace("\"amount\":\"1\"", "\"amount\":" + h), admin)).as("payment " + h).isEqualTo(400);
            assertThat(lastBody).as("payment " + h).doesNotContain("SENTINEL").doesNotContain("Exception").doesNotContain("com.hsp").doesNotContain("jackson");
            assertThat(lastBody.replaceAll("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}", "")).as("payment %s, without the request id, in which e999 can stand by chance", h).doesNotContain("e999");
            assertThat(send("POST", "/api/v1/payments/preview", "{\"flatId\":\"" + flat + "\",\"amount\":" + h + "}", admin)).as("preview " + h).isEqualTo(400);
            // opening balances, both amounts
            for (String f : List.of("owes", "advance")) {
                String row = "{\"flatId\":\"" + flat + "\",\"owes\":" + ("owes".equals(f) ? h : "null") + ",\"advance\":" + ("advance".equals(f) ? h : "null") + ",\"version\":null}";
                assertThat(send("PUT", "/api/v1/opening-balances", "{\"asOn\":\"2026-11-30\",\"setupVersion\":null,\"rows\":[" + row + "]}", admin)).as("opening " + f + " " + h).isEqualTo(400);
                assertThat(lastBody).as("opening " + f + " " + h).doesNotContain("SENTINEL").doesNotContain("com.hsp");
            }
            // rates: new head and a new rate
            assertThat(send("POST", "/api/v1/charge-heads", "{\"name\":\"Rate" + Math.abs(h.hashCode()) + "\",\"description\":null,\"method\":\"FIXED_PER_FLAT\",\"appliesTo\":\"ALL_FLATS\",\"displayOrder\":3,\"rate\":"
                    + "{\"residentialRate\":" + h + ",\"commercialRate\":null,\"unitRate\":null}}", admin)).as("head rate " + h).isBetween(400, 422);
            assertThat(send("POST", "/api/v1/charge-heads/" + head + "/rates", "{\"effectiveFrom\":\"2027-03\",\"residentialRate\":" + h + ",\"version\":" + hv + "}", admin)).as("new rate " + h).isEqualTo(400);
            // late fee settings: rate and amount
            for (String f : List.of("rate", "amount")) {
                String lf = "{\"method\":\"" + ("rate".equals(f) ? "SIMPLE_INTEREST" : "FIXED_AMOUNT") + "\",\"rate\":" + ("rate".equals(f) ? h : "null") + ",\"amount\":" + ("amount".equals(f) ? h : "null") + ",\"graceDays\":0}";
                assertThat(send("PUT", "/api/v1/billing-settings", "{\"autoBilling\":false,\"firstBillingMonth\":\"2026-12\",\"billDay\":1,\"dueDays\":15,\"billNote\":null,\"version\":" + sv + ",\"lateFee\":" + lf + "}", admin))
                        .as("late fee " + f + " " + h).isEqualTo(400);
                assertThat(lastBody).as("late fee " + f + " " + h).doesNotContain("SENTINEL").doesNotContain("com.hsp");
            }
        }
        // nothing was saved
        assertThat(owner.queryForObject("select count(*) from payment where society_id = ?", Integer.class, admin.society().getId())).isZero();
        assertThat(owner.queryForObject("select count(*) from opening_balance where society_id = ?", Integer.class, admin.society().getId())).isZero();
        // very long numbers and a number instead of a string where a string is the rule: 400, never 500
        String longDigits = "9".repeat(1200);
        String longFraction = "0." + "0".repeat(1200) + "1";
        for (String h : List.of("\"" + longDigits + "\"", longDigits, "\"" + longFraction + "\"", longFraction, "\"" + "1".repeat(100000) + "\"")) {
            int s = send("POST", "/api/v1/payments", upi(flat, "1", "UPISEC000002").replace("\"amount\":\"1\"", "\"amount\":" + h), admin);
            assertThat(s).as("long number of %d characters", h.length()).isBetween(400, 499);
            assertThat(lastBody.length()).as("the answer must not repeat the number").isLessThan(2000);
        }
        // the old behaviour stays: a plain number or string is read, a positive amount above what is owed is advance
        assertThat(send("POST", "/api/v1/payments", upi(flat, "100.5", "UPISEC000003").replace("\"amount\":\"100.5\"", "\"amount\":100.5"), admin)).isEqualTo(201);
        // negative or zero or a 3-decimal amount
        for (String h : List.of("\"-0.01\"", "-5", "\"0\"", "\"0.00\"", "\"1.001\"", "\"+5.00\"x")) {
            assertThat(send("POST", "/api/v1/payments", upi(flat, "1", "UPISEC000004").replace("\"amount\":\"1\"", "\"amount\":" + h), admin)).as(h).isBetween(400, 422);
        }
    }

    @Test
    void extraFieldsAndOtherMethodsOnAPaymentChangeNothing() throws Exception {
        society("SN", 1, "3837.50", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), null);
        flat = flats.get(0);
        String form = upi(flat, "300.00", "UPIEXTRA0001");
        String evil = form.substring(0, form.length() - 1) + ",\"status\":\"REVERSED\",\"receiptNumber\":\"R/2026-27/999999\",\"societyId\":\"" + UUID.randomUUID() + "\",\"recordedByName\":\"Mallory\",\"receiptDate\":\"2020-01-01\""
                + ",\"id\":\"" + UUID.randomUUID() + "\",\"version\":7,\"recordedByMemberId\":\"" + UUID.randomUUID() + "\",\"financialYear\":\"2001-02\"}";
        MvcResult r = api.pay(admin, evil).andReturn();
        assertThat(r.getResponse().getStatus()).isIn(201, 400);
        if (r.getResponse().getStatus() == 201) {
            String id = JsonPath.read(body(r), "$.payment.id");
            var row = owner.queryForMap("select status, receipt_number, society_id::text sid, recorded_by_name, receipt_date::text rd, financial_year, version from payment where id = ?::uuid", id);
            assertThat(row.get("status")).isEqualTo("RECORDED");
            assertThat(row.get("receipt_number").toString()).startsWith("R/2026-").doesNotContain("999999");
            assertThat(row.get("sid")).isEqualTo(admin.society().getId().toString());
            assertThat(row.get("recorded_by_name")).isNotEqualTo("Mallory");
            assertThat(row.get("rd").toString()).doesNotStartWith("2020");
            assertThat(row.get("financial_year")).isNotEqualTo("2001-02");
            for (String m : List.of("PUT", "PATCH", "DELETE")) {
                var req = switch (m) {
                    case "PUT" -> MockMvcRequestBuilders.put("/api/v1/payments/" + id);
                    case "PATCH" -> MockMvcRequestBuilders.patch("/api/v1/payments/" + id);
                    default -> MockMvcRequestBuilders.delete("/api/v1/payments/" + id);
                };
                int s = mvc.perform(req.header("Authorization", admin.bearer()).contentType("application/json").content("{\"amount\":\"1.00\"}")).andReturn().getResponse().getStatus();
                assertThat(s).as(m).isIn(404, 405);
            }
            assertThat(owner.queryForObject("select amount::text from payment where id = ?::uuid", String.class, id)).isEqualTo("300.00");
        }
        // the amount above what is owed is advance, never a negative due
        String acc = account(flat);
        assertThat(dec(acc, "$.totalDues")).isGreaterThanOrEqualTo(java.math.BigDecimal.ZERO);
        assertThat(dec(acc, "$.advance")).isGreaterThanOrEqualTo(java.math.BigDecimal.ZERO);
    }

    // ---------------------------------------------------------------- SEC-9: free text and the PDF

    @Test
    void hostileTextIsPrintedLiterallyAndThePdfCanDoNothing(CapturedOutput output) throws Exception {
        society("SO", 1, "3837.50", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), interest("12.00", 0));
        flat = flats.get(0);
        owner.update("update society set name = ? where id = ?", "Green <b>Acres</b> & Co <img src=\"http://example.com/s\">", admin.society().getId());
        long sv0 = ((Number) JsonPath.read(body(call(admin, "/api/v1/billing-settings")), "$.version")).longValue();
        String note = "<img src=\"http://example.com/n\"> %s ${x} " + "N".repeat(400);
        api.put(admin, "/api/v1/billing-settings", "{\"autoBilling\":false,\"firstBillingMonth\":\"2026-12\",\"billDay\":1,\"dueDays\":15,\"billNote\":" + js(note) + ",\"version\":" + sv0 + "}").andExpect(status().isOk());
        api.head(admin, "Lift & Co", "FIXED_PER_FLAT", "ALL_FLATS", 3, "10.00", null, null);
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
        day(LocalDate.of(2026, 12, 5));
        String[] payers = {"<b>A & B</b>", "<img src=\"http://example.com/x\">", "&lt;script&gt;", "%s ${x} (a) \\", "=1+1", "A".repeat(100), "Murugan \u0BA4\u0BAE\u0BBF\u0BB4\u0BCD", "Emoji \uD83D\uDE00 test", "\u0928\u092E\u0938\u094D\u0924\u0947 Asha"};
        int n = 0;
        List<String> receipts = new ArrayList<>();
        for (String payer : payers) {
            String remark = payer.length() > 100 ? "B".repeat(200) : payer;
            MvcResult r = api.pay(admin, jform(flat, "10.00", "UPI", "2026-12-05", String.format("UPIHOSTILE%02d", ++n), null, null, null, payer, remark)).andReturn();
            assertThat(r.getResponse().getStatus()).as("payer %s", payer).isEqualTo(201);
            String id = JsonPath.read(body(r), "$.payment.id");
            MvcResult pdf = call(admin, "/api/v1/payments/" + id + "/receipt");
            assertThat(pdf.getResponse().getStatus()).as("receipt of %s", payer).isEqualTo(200);
            byte[] bytes = pdf.getResponse().getContentAsByteArray();
            assertThat(PdfSafety.problems(bytes)).as("active content in the receipt of payer %s", payer).isEmpty();
            String text = PdfText.of(bytes);
            if (payer.equals("<b>A & B</b>") || payer.equals("=1+1") || payer.equals("%s ${x} (a) \\")) {
                assertThat(text).as("literal text").contains(payer);
            }
            assertThat(pdf.getResponse().getHeader("Content-Disposition")).matches("attachment; filename=\"Receipt-R-2026-27-\\d{6}\\.pdf\"(; filename\\*=UTF-8.*)?");
            assertThat(pdf.getResponse().getHeader("Cache-Control")).contains("no-store");
            assertThat(pdf.getResponse().getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
            receipts.add(id);
        }
        // the society name with markup and an outside address is only text
        String bytesSociety = PdfText.of(call(admin, "/api/v1/payments/" + receipts.get(0) + "/receipt").getResponse().getContentAsByteArray());
        assertThat(bytesSociety).contains("Green <b>Acres</b> & Co");
        // the bill PDF too
        byte[] bill = call(admin, "/api/v1/bills/" + billId(flat, YearMonth.of(2026, 12)) + "/pdf").getResponse().getContentAsByteArray();
        assertThat(PdfSafety.problems(bill)).isEmpty();
        assertThat(PdfText.of(bill)).contains("Green <b>Acres</b>").contains("<img src=\"http://example.com/n\">").contains("Lift & Co");
        // the document information carries no person, host or path
        for (String info : PdfSafety.info(bill)) {
            assertThat(info).doesNotContain("\\").doesNotContain("C:").doesNotContain("Acer").doesNotContain("@");
        }
        // control characters, line breaks and right-to-left marks are refused, in every free text of the payment
        for (String bad : new String[] {"A\nB", "A\u0000B", "A\u200FB", "A\u202EB", "A\tB", "A\u2028B", "A\u0085B", "A\rB", "A\u001BB", "A\u2066B"}) {
            assertThat(send("POST", "/api/v1/payments", jform(flat, "10.00", "UPI", "2026-12-05", "UPIBADTEXT01", null, null, null, bad, null), admin)).as("payer " + bad).isEqualTo(400);
            assertThat(send("POST", "/api/v1/payments", jform(flat, "10.00", "UPI", "2026-12-05", "UPIBADTEXT01", null, null, null, "Asha", bad), admin)).as("remark " + bad).isEqualTo(400);
            assertThat(send("POST", "/api/v1/payments/" + receipts.get(0) + "/reverse", "{\"kind\":\"PAYMENT_FAILED\",\"reason\":" + js("xx" + bad + "yy") + ",\"version\":0}", admin)).as("reason " + bad).isEqualTo(400);
            assertThat(send("POST", "/api/v1/payments", jform(flat, "10.00", "CHEQUE", "2026-12-05", null, "123456", "2026-12-04", bad, "Asha", null), admin)).as("bank " + bad).isEqualTo(400);
        }
        // 201 characters in a remark, 101 in a payer: refused
        assertThat(send("POST", "/api/v1/payments", jform(flat, "10.00", "UPI", "2026-12-05", "UPILONGTEXT1", null, null, null, "A".repeat(101), null), admin)).isEqualTo(400);
        assertThat(send("POST", "/api/v1/payments", jform(flat, "10.00", "UPI", "2026-12-05", "UPILONGTEXT2", null, null, null, "Asha", "C".repeat(201)), admin)).isEqualTo(400);
        // a reversal reason with markup is stored as typed and is NOT printed in the PDF
        assertThat(send("POST", "/api/v1/payments/" + receipts.get(1) + "/reverse", "{\"kind\":\"PAYMENT_FAILED\",\"reason\":\"<script>alert(1)</script> secretreason\",\"version\":0}", admin)).isEqualTo(200);
        String reversed = PdfText.of(call(admin, "/api/v1/payments/" + receipts.get(1) + "/receipt").getResponse().getContentAsByteArray());
        assertThat(reversed).contains("CANCELLED").doesNotContain("secretreason").doesNotContain("script");
        // the log has none of it
        assertThat(output.getAll()).doesNotContain("secretreason").doesNotContain("Murugan").doesNotContain("UPIHOSTILE");
        // no address works without a login
        for (String p : List.of("/api/v1/payments/" + receipts.get(0) + "/receipt", "/api/v1/bills/" + billId(flat, YearMonth.of(2026, 12)) + "/pdf")) {
            assertThat(mvc.perform(MockMvcRequestBuilders.get(p)).andReturn().getResponse().getStatus()).isEqualTo(401);
            assertThat(mvc.perform(MockMvcRequestBuilders.get(p).header("Authorization", "Bearer " + UUID.randomUUID())).andReturn().getResponse().getStatus()).isEqualTo(401);
            assertThat(mvc.perform(MockMvcRequestBuilders.get(p + "?access_token=x&token=x")).andReturn().getResponse().getStatus()).isEqualTo(401);
        }
    }

    // ---------------------------------------------------------------- SEC-10: logs and audit rows of every action

    @Test
    void logsAndAuditRowsOfEveryActionHoldNoPayerReferenceBankAmountMobileOrName(CapturedOutput output) throws Exception {
        society("SP", 1, "3837.50", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), interest("12.00", 0));
        flat = flats.get(0);
        Member res = BillsApiSupport.person(login, admin, "Quentin Zorander", Role.OWNER);
        BillsApiSupport.addOwner(api, admin, flat, res);
        String mobile = owner.queryForObject("select p.mobile from society_member m join person p on p.id = m.person_id where m.id = ?", String.class, res.getId());
        api.put(admin, "/api/v1/opening-balances", "{\"asOn\":\"2026-11-30\",\"setupVersion\":null,\"rows\":[{\"flatId\":\"" + flat + "\",\"owes\":\"7654.32\",\"advance\":null,\"version\":null}]}").andExpect(status().isOk());
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
        day(LocalDate.of(2027, 1, 1));
        run(YearMonth.of(2027, 1));
        day(LocalDate.of(2027, 1, 3));
        String id = PaymentsApi.read(api.pay(admin, PaymentsApi.form(flat, "8765.43", "CHEQUE", LocalDate.of(2027, 1, 3), null, "765432", LocalDate.of(2027, 1, 2), "Zeta Bank Ltd", "Yvonne Paxton", "remarkZZ"))
                .andExpect(status().isCreated()), "$.payment.id");
        api.pay(admin, PaymentsApi.form(flat, "8765.43", "CHEQUE", LocalDate.of(2027, 1, 3), null, "765432", LocalDate.of(2027, 1, 2), "Zeta Bank Ltd", "Yvonne Paxton", "remarkZZ")).andExpect(status().isConflict());
        api.pay(admin, PaymentsApi.form(flat, "0.00", "UPI", LocalDate.of(2027, 1, 3), "UPILOGREF99", null, null, null, "Yvonne Paxton", null)).andExpect(status().isBadRequest());
        api.get(admin, "/api/v1/payments?search=765432").andExpect(status().isOk());
        api.get(admin, "/api/v1/dues?search=SP").andExpect(status().isOk());
        api.get(admin, "/api/v1/flat-accounts/" + flat).andExpect(status().isOk());
        String jan = billId(flat, YearMonth.of(2027, 1));
        api.post(admin, "/api/v1/bills/" + jan + "/waive-late-fee", "{\"reason\":\"waiverreasonQQ\"}").andExpect(status().isOk());
        api.post(admin, "/api/v1/bills/" + jan + "/waive-late-fee", "{\"reason\":\"waiverreasonQQ\"}").andExpect(status().isConflict());
        api.post(admin, "/api/v1/payments/" + id + "/reverse", "{\"kind\":\"PAYMENT_FAILED\",\"reason\":\"reversereasonQQ\",\"version\":0}").andExpect(status().isOk());
        api.put(admin, "/api/v1/opening-balances", "{\"asOn\":\"2026-11-30\",\"setupVersion\":null,\"rows\":[{\"flatId\":\"" + flat + "\",\"owes\":\"1111.11\",\"advance\":null,\"version\":0}]}").andReturn();
        LoggedIn r = as(res);
        api.get(r, "/api/v1/my-payments/" + id).andReturn();
        api.get(r, "/api/v1/my-payments/" + id + "/receipt").andReturn();
        api.get(r, "/api/v1/my-bills/" + jan + "/pdf").andReturn();
        api.get(r, "/api/v1/my-dues").andReturn();
        String log = output.getAll();
        assertThat(log).contains("request completed");
        for (String secret : new String[] {"Quentin", "Zorander", "Yvonne", "Paxton", "765432", "Zeta Bank", "8765.43", "7654.32", "1111.11", "remarkZZ", "waiverreasonQQ", "reversereasonQQ", "UPILOGREF99", mobile,
                mobile.replace("+91", "")}) {
            assertThat(log).as("the log must not contain %s", secret).doesNotContain(secret);
        }
        // audit rows of the society: every action of this test has its row, and none holds a name, a mobile number, a reference or a bank
        var rows = owner.queryForList("select action, actor, detail::text d from audit_log where society_id = ? order by occurred_at, id", admin.society().getId());
        List<Object> actions = rows.stream().map(m -> m.get("action")).toList();
        assertThat(actions).contains("PAYMENT_RECORDED", "PAYMENT_REVERSED", "LATE_FEE_WAIVED", "OPENING_DATE_CHANGED", "OPENING_BALANCE_CHANGED", "BILL_RUN");
        for (var row : rows) {
            String all = row.get("actor") + " " + row.get("d");
            for (String secret : new String[] {"Quentin", "Zorander", "Yvonne", "Paxton", "765432", "Zeta Bank", "remarkZZ", "UPILOGREF99", mobile, mobile.replace("+91", "")}) {
                assertThat(all).as("audit row %s must not contain %s", row.get("action"), secret).doesNotContain(secret);
            }
        }
        assertThat(owner.queryForObject("select count(*) from audit_log where action = 'PAYMENT_RECORDED' and society_id = ?", Integer.class, admin.society().getId())).isEqualTo(1);
    }

    // ---------------------------------------------------------------- SEC-12: opening balances (version token, size, foreign flats) and refused state changes

    @Test
    void openingBalanceTokensForeignFlatsSizeAndRefusedStateChangesAnswerCleanly() throws Exception {
        society("ST", 2, "3837.50", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), interest("12.00", 0));
        String f1 = flats.get(0);
        String f2 = flats.get(1);
        LoggedIn other = login.active(Set.of(Role.SOCIETY_ADMIN));
        String foreignFlat = api.flat(other, api.wing(other, "SU"), "1");
        String put = "/api/v1/opening-balances";
        String ok = "{\"asOn\":\"2026-11-30\",\"setupVersion\":null,\"rows\":[{\"flatId\":\"" + f1 + "\",\"owes\":\"100.00\",\"advance\":null,\"version\":null},{\"flatId\":\"" + f2 + "\",\"owes\":\"200.00\",\"advance\":null,\"version\":null}]}";
        assertThat(send("PUT", put, ok, admin)).isEqualTo(200);
        String page = body(call(admin, put));
        long v1 = ((Number) JsonPath.<List<Object>>read(page, "$.rows[?(@.flatId == '" + f1 + "')].version").get(0)).longValue();
        long v2 = ((Number) JsonPath.<List<Object>>read(page, "$.rows[?(@.flatId == '" + f2 + "')].version").get(0)).longValue();
        long setup = ((Number) JsonPath.read(page, "$.setupVersion")).longValue();
        assertThat(v1).isBetween(0L, (1L << 52) - 1);
        // the token of flat 1 does not open flat 2, a guessed token does not, nothing changes
        for (long wrong : new long[] {v1, 0L, 1L, -1L, Long.MAX_VALUE, v2 + 1}) {
            int s = send("PUT", put, "{\"asOn\":\"2026-11-30\",\"setupVersion\":" + setup + ",\"rows\":[{\"flatId\":\"" + f2 + "\",\"owes\":\"999.00\",\"advance\":null,\"version\":" + wrong + "}]}", admin);
            assertThat(s).as("wrong token %d", wrong).isEqualTo(409);
            assertThat(lastBody).doesNotContain("Exception").doesNotContain("com.hsp").doesNotContain("org.hibernate").doesNotContain("optimistic");
        }
        assertThat(owner.queryForObject("select amount::text from opening_balance where flat_id = ?::uuid and deleted_at is null", String.class, f2)).isEqualTo("200.00");
        // a flat of another society: a field error, no label of that flat, nothing saved there
        int s = send("PUT", put, "{\"asOn\":\"2026-11-30\",\"setupVersion\":" + setup + ",\"rows\":[{\"flatId\":\"" + foreignFlat + "\",\"owes\":\"5.00\",\"advance\":null,\"version\":null}]}", admin);
        assertThat(s).isEqualTo(400);
        assertThat(lastBody).contains("rows[0].flatId").doesNotContain("SU-1").doesNotContain(foreignFlat.substring(0, 8) + "-x");
        assertThat(owner.queryForObject("select count(*) from opening_balance where flat_id = ?::uuid", Integer.class, foreignFlat)).isZero();
        // 5,001 rows are refused; 5,000 are not refused for their number
        StringBuilder big = new StringBuilder("{\"asOn\":\"2026-11-30\",\"setupVersion\":" + setup + ",\"rows\":[");
        for (int i = 0; i < 5001; i++) {
            big.append(i == 0 ? "" : ",").append("{\"flatId\":\"").append(UUID.randomUUID()).append("\",\"owes\":\"1.00\",\"advance\":null,\"version\":null}");
        }
        assertThat(send("PUT", put, big.append("]}").toString(), admin)).isEqualTo(400);
        // both amounts in one row, the same flat twice, a date after today, a date after the first billing month
        assertThat(send("PUT", put, "{\"asOn\":\"2026-11-30\",\"setupVersion\":" + setup + ",\"rows\":[{\"flatId\":\"" + f1 + "\",\"owes\":\"1.00\",\"advance\":\"1.00\",\"version\":" + v1 + "}]}", admin)).isEqualTo(400);
        assertThat(send("PUT", put, "{\"asOn\":\"2099-01-01\",\"setupVersion\":" + setup + ",\"rows\":[]}", admin)).isEqualTo(400);
        assertThat(send("PUT", put, "{\"asOn\":\"2026-12-15\",\"setupVersion\":" + setup + ",\"rows\":[]}", admin)).isEqualTo(400);
        // a payment, then: reverse with a stale version, reverse twice, waive a bill without a late fee, waive a cancelled bill, cancel a bill that has a payment
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
        String id = pay(f1, "100.00", "UPIST0000001");
        assertThat(send("POST", "/api/v1/payments/" + id + "/reverse", "{\"kind\":\"PAYMENT_FAILED\",\"reason\":\"Cheque bounced\",\"version\":5}", admin)).isEqualTo(409);
        assertThat(lastBody).doesNotContain("Exception").doesNotContain("com.hsp");
        assertThat(send("POST", "/api/v1/payments/" + id + "/reverse", "{\"kind\":\"PAYMENT_FAILED\",\"reason\":\"Cheque bounced\",\"version\":null}", admin)).isBetween(400, 409);
        assertThat(send("POST", "/api/v1/payments/" + id + "/reverse", "{\"kind\":\"PAYMENT_FAILED\",\"reason\":\"Cheque bounced\",\"version\":0}", admin)).isEqualTo(200);
        assertThat(send("POST", "/api/v1/payments/" + id + "/reverse", "{\"kind\":\"PAYMENT_FAILED\",\"reason\":\"Cheque bounced\",\"version\":0}", admin)).isEqualTo(409);
        assertThat(send("POST", "/api/v1/payments/" + id + "/reverse", "{\"kind\":\"OTHER\",\"reason\":\"Cheque bounced\",\"version\":0}", admin)).isEqualTo(400);
        String dec2 = billId(f2, YearMonth.of(2026, 12));
        assertThat(send("POST", "/api/v1/bills/" + dec2 + "/waive-late-fee", "{\"reason\":\"Nothing to waive\"}", admin)).isEqualTo(409);
        assertThat(lastBody).contains("NO_LATE_FEE");
        String paid = pay(f2, "400.00", "UPIST0000002");
        assertThat(send("POST", "/api/v1/bills/" + dec2 + "/cancel", "{\"reason\":\"Cancel with money\",\"version\":0}", admin)).isEqualTo(409);
        assertThat(lastBody).contains("BILL_HAS_PAYMENT");
        String dec1 = billId(f1, YearMonth.of(2026, 12));
        assertThat(send("POST", "/api/v1/bills/" + dec1 + "/cancel", "{\"reason\":\"Cancel without money\",\"version\":" + ((Number) JsonPath.read(body(call(admin, "/api/v1/bills/" + dec1)), "$.version")).longValue() + "}", admin))
                .isBetween(200, 299);
        assertThat(send("POST", "/api/v1/bills/" + dec1 + "/waive-late-fee", "{\"reason\":\"Cancelled bill\"}", admin)).isBetween(400, 409);
        assertThat(paid).isNotBlank();
    }

    // ---------------------------------------------------------------- SEC-13: query parameters of the new lists

    @Test
    void junkInSortFilterAndSearchOfTheNewListsIsRefusedOrPlainTextAndNeverAServerError() throws Exception {
        residentWorld("SV");
        LoggedIn n = as(newOwner);
        String evil = "%27%3B%20drop%20table%20payment%3B--";
        List<String> committee = List.of("/api/v1/payments?sort=" + evil, "/api/v1/payments?sort=societyId", "/api/v1/payments?sort=reference,desc", "/api/v1/payments?sort=amount;drop", "/api/v1/payments?search=%25",
                "/api/v1/payments?search=_", "/api/v1/payments?search=" + evil, "/api/v1/payments?search=" + "a".repeat(41), "/api/v1/payments?mode=CRYPTO", "/api/v1/payments?status=VOID", "/api/v1/payments?flatId=nope",
                "/api/v1/payments?wingId=" + UUID.randomUUID(), "/api/v1/payments?receivedFrom=2027-13-45", "/api/v1/payments?size=100000", "/api/v1/payments?page=-1", "/api/v1/dues?sort=" + evil,
                "/api/v1/dues?sort=password", "/api/v1/dues?view=ALL", "/api/v1/dues?band=D999", "/api/v1/dues?search=" + evil, "/api/v1/dues?size=0", "/api/v1/dues?overdueOnly=maybe",
                "/api/v1/bills?sort=" + evil, "/api/v1/bills?paymentStatus=OVERDUE", "/api/v1/bills?paymentStatus=" + evil, "/api/v1/flat-accounts/notauuid", "/api/v1/payments/notauuid", "/api/v1/opening-balances?x=1");
        for (String p : committee) {
            int s = code(admin, p);
            assertThat(s).as(p).isBetween(200, 499);
            if (p.contains("sort=") && !p.contains("sort=amount;drop") && !p.contains("password") && (p.contains("societyId") || p.contains("drop") || p.contains("reference"))) {
                assertThat(s).as("a sort that is not on the list: " + p).isBetween(400, 499);
            }
        }
        assertThat(JsonPath.<Integer>read(body(call(admin, "/api/v1/payments?search=%25")), "$.totalItems")).isZero();
        assertThat(JsonPath.<Integer>read(body(call(admin, "/api/v1/payments?search=_")), "$.totalItems")).isZero();
        for (String p : List.of("/api/v1/my-payments?sort=" + evil, "/api/v1/my-payments?sort=flatId", "/api/v1/my-payments?flatId=nope", "/api/v1/my-bills?sort=total", "/api/v1/my-bills?sort=" + evil, "/api/v1/my-payments?size=100000")) {
            assertThat(code(n, p)).as(p).isBetween(200, 499);
        }
        assertThat(code(n, "/api/v1/my-payments?sort=flatId")).isBetween(400, 499);
        assertThat(code(n, "/api/v1/my-bills?sort=total")).isBetween(400, 499);
    }

    // ---------------------------------------------------------------- SEC-11: the database as the application role

    @Test
    void theApplicationRoleCannotReachOtherSocietiesOrChangeTheHistory() throws Exception {
        society("SQ", 1, "3837.50", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), interest("12.00", 0));
        // all eight tables: row-level security on, the application role is not the owner, no DELETE, no TRUNCATE, no bypass
        for (String t : List.of("payment", "opening_balance_setup", "opening_balance", "flat_due", "flat_credit", "money_allocation", "bill_late_fee", "late_fee_waiver")) {
            assertThat(owner.queryForObject("select relrowsecurity from pg_class where relname = ?", Boolean.class, t)).as("RLS on " + t).isTrue();
            assertThat(owner.queryForObject("select pg_get_userbyid(relowner) <> 'hsp_app' from pg_class where relname = ?", Boolean.class, t)).as("owner of " + t).isTrue();
            assertThat(owner.queryForObject("select has_table_privilege('hsp_app', ?, 'DELETE')", Boolean.class, t)).as("DELETE on " + t).isFalse();
            assertThat(owner.queryForObject("select has_table_privilege('hsp_app', ?, 'TRUNCATE')", Boolean.class, t)).as("TRUNCATE on " + t).isFalse();
            assertThat(owner.queryForObject("select count(*) from pg_policies where tablename = ? and policyname = 'society_isolation'", Integer.class, t)).as("policy on " + t).isEqualTo(1);
        }
        assertThat(owner.queryForObject("select rolsuper or rolbypassrls from pg_roles where rolname = 'hsp_app'", Boolean.class)).isFalse();
        // the payment row is not protected against an UPDATE by the application role itself: recorded in the report as an observation
        assertThat(owner.queryForObject("select has_table_privilege('hsp_app', 'payment', 'UPDATE')", Boolean.class)).isTrue();
    }
}
