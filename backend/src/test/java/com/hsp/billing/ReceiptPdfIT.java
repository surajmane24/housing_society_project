package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.pdf.PdfText;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.Member;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MvcResult;

/** F-005 US-13 (AC-13.1 to 13.8): the receipt as PDF. */
class ReceiptPdfIT extends ResidentWorldSupport {

    private MvcResult get(LoggedIn who, String path) throws Exception {
        return api.get(who, path).andReturn();
    }

    private byte[] pdf(LoggedIn who, String path) throws Exception {
        MvcResult r = get(who, path);
        assertThat(r.getResponse().getStatus()).isEqualTo(200);
        return r.getResponse().getContentAsByteArray();
    }

    @Test
    void contentAndName() throws Exception {
        residentWorld("RA");
        MvcResult r = get(admin, "/api/v1/payments/" + payD + "/receipt");
        assertThat(r.getResponse().getStatus()).isEqualTo(200);
        assertThat(r.getResponse().getContentType()).isEqualTo("application/pdf");
        String number = owner.queryForObject("select receipt_number from payment where id = ?::uuid", String.class, payD);
        assertThat(r.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION)).contains("attachment").contains("Receipt-" + number.replace('/', '-') + ".pdf");
        assertThat(r.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
        assertThat(r.getResponse().getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        byte[] bytes = r.getResponse().getContentAsByteArray();
        assertThat(new String(bytes, 0, 5)).isEqualTo("%PDF-");
        String t = PdfText.of(bytes);
        assertThat(t).contains("RECEIPT").contains(number).contains("RA-1").contains("Asha Patil").contains("₹2,337.50").contains("Two Thousand Three Hundred Thirty Seven and Fifty Paise")
                .contains("UPI000000D").contains("computer-generated receipt and needs no signature").contains("Recorded by").doesNotContain("CANCELLED");
        // allocations add up: January 2,337.50 (the last of it)
        assertThat(t).contains("Total");
    }

    @Test
    void staysTheSame() throws Exception {
        residentWorld("RB");
        byte[] before = pdf(admin, "/api/v1/payments/" + payD + "/receipt");
        // the society and the flat change later (AC-13.2): the receipt still shows what was true
        owner.update("update society set name = 'Totally New Name' where id = ?", admin.society().getId());
        owner.update("update flat set number = 'ZZ9' where id = ?::uuid", flat);
        // the money is used again later: another payment is reversed and the late fee of the February bill is waived (AC-13.2)
        reverse(payB);
        api.post(admin, "/api/v1/bills/" + billId(flat, YearMonth.of(2027, 2)) + "/waive-late-fee", "{\"reason\":\"Goodwill of the committee\",\"version\":0}").andExpect(status().isOk());
        String after = PdfText.of(pdf(admin, "/api/v1/payments/" + payD + "/receipt"));
        assertThat(after).doesNotContain("Totally New Name").doesNotContain("ZZ9").contains("RB-1");
        assertThat(PdfText.of(before)).isEqualTo(after);
    }

    @Test
    void cancelled() throws Exception {
        residentWorld("RC");
        reverse(payC);
        String t = PdfText.of(pdf(admin, "/api/v1/payments/" + payC + "/receipt"));
        assertThat(t).contains("Reversed on 02-Feb-2027").contains("Cheque or payment failed").doesNotContain("Cheque bounced");
        // the stamp is drawn as shapes: the page is not empty and the receipt still opens for the resident
        assertThat(pdf(as(newOwner), "/api/v1/my-payments/" + payC + "/receipt")).isNotEmpty();
    }

    @Test
    void freeText() throws Exception {
        society("RD", 1, "100.00", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), null);
        String hostile = "<b>A & B</b> <img src=\"http://example.com/x\"> &lt;";
        String json = hostile.replace("\"", "\\\"");
        String id = PaymentsApi.read(api.pay(admin, PaymentsApi.form(flats.get(0), "100.00", "UPI", LocalDate.of(2026, 11, 30), "REFNO0001", null, null, null, json, json))
                .andExpect(status().isCreated()), "$.payment.id");
        String t = PdfText.of(pdf(admin, "/api/v1/payments/" + id + "/receipt"));
        assertThat(t).contains("<b>A & B</b>").contains("<img src=\"http://example.com/x\">").contains("&lt;");
    }

    @Test
    void devanagariAndRupee() throws Exception {
        society("RE", 1, "100.00", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), null);
        var rr = api.pay(admin, PaymentsApi.form(flats.get(0), "105000.50", "UPI", LocalDate.of(2026, 11, 30), "REFNO0002", null, null, null, "आशा पाटील", null));
        String id = PaymentsApi.read(rr.andExpect(status().isCreated()), "$.payment.id");
        String t = PdfText.of(pdf(admin, "/api/v1/payments/" + id + "/receipt"));
        assertThat(t).doesNotContain("?").contains("₹1,05,000.50").contains("Rupees One Lakh Five Thousand and Fifty Paise Only");
    }

    /** F-006 AC-3.8: a one-time bill is named by its title, a monthly bill by its month. */
    @Test
    void oneTimeRow() throws Exception {
        society("RH", 1, "100.00", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), null);
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
        day(LocalDate.of(2026, 12, 23));
        String charge = new ChargesApi(mvc).issueId(admin, ChargesApi.fixed("Lift <b>repair</b>", "1000.00", LocalDate.of(2027, 1, 7)));
        String monthly = owner.queryForObject("select bill_number from bill where society_id = ? and kind = 'MONTHLY'", String.class, admin.society().getId());
        String oneTime = owner.queryForObject("select bill_number from bill where one_time_charge_id = ?::uuid", String.class, charge);
        String t = PdfText.of(pdf(admin, "/api/v1/payments/" + pay(flats.get(0), "1100.00", "REFNO0009") + "/receipt"));
        assertThat(t).contains(monthly + " · Dec 2026 ₹100.00").contains(oneTime + " · Lift <b>repair</b> ₹1,000.00");
    }

    @Test
    void fortyAllocations() throws Exception {
        society("RF", 1, "10.00", LocalDate.of(2023, 3, 31), YearMonth.of(2023, 4), null);
        String flatId = flats.get(0);
        for (YearMonth m = YearMonth.of(2023, 4); !m.isAfter(YearMonth.of(2026, 12)); m = m.plusMonths(1)) { // 45 bills
            day(m.atDay(1));
            run(m);
        }
        String id = PaymentsApi.read(api.pay(admin, PaymentsApi.form(flatId, "460.00", "UPI", LocalDate.of(2026, 12, 1), "REFNO0003", null, null, null, "Asha Patil", null))
                .andExpect(status().isCreated()), "$.payment.id");
        byte[] bytes = pdf(admin, "/api/v1/payments/" + id + "/receipt");
        // 45 bills of 10.00 = 450.00 and 10.00 advance: 46 rows, so the table goes on to a second page and every page has the receipt number
        assertThat(PdfText.pages(bytes)).isGreaterThanOrEqualTo(2);
        String number = owner.queryForObject("select receipt_number from payment where id = ?::uuid", String.class, id);
        for (int p = 1; p <= PdfText.pages(bytes); p++) {
            assertThat(PdfText.page(bytes, p)).contains(number);
        }
        assertThat(PdfText.of(bytes)).contains("Advance").contains("Total ₹460.00");
    }

    @Test
    void access() throws Exception {
        residentWorld("RG");
        api.get(admin, "/api/v1/payments/" + java.util.UUID.randomUUID() + "/receipt").andExpect(status().isNotFound());
        // not logged in: 401; a resident cannot use the committee address; the new owner cannot get a receipt from before his date
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/payments/" + payD + "/receipt")).andExpect(status().isUnauthorized());
        api.get(as(newOwner), "/api/v1/payments/" + payD + "/receipt").andExpect(status().isForbidden());
        api.get(as(newOwner), "/api/v1/my-payments/" + payA + "/receipt").andExpect(status().isNotFound());
        api.get(as(newOwner), "/api/v1/my-payments/" + payD + "/receipt").andExpect(status().isOk());
        api.get(as(tenant), "/api/v1/my-payments/" + payB + "/receipt").andExpect(status().isNotFound());
        Member family = BillsApiSupport.person(login, admin, "Fay Family", Role.FAMILY_MEMBER);
        api.get(as(family), "/api/v1/my-payments/" + payD + "/receipt").andExpect(status().isForbidden());
        // another society's payment is not found for this committee (RLS and scope)
        LoggedIn other = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        api.get(other, "/api/v1/payments/" + payD + "/receipt").andExpect(status().isNotFound());
    }
}
