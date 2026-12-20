package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.pdf.PdfText;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MvcResult;

/** F-005 US-14 (AC-14.1, 14.2): the bill as PDF. */
class BillPdfIT extends ResidentWorldSupport {

    private byte[] pdf(LoggedIn who, String path) throws Exception {
        MvcResult r = api.get(who, path).andExpect(status().isOk()).andReturn();
        assertThat(r.getResponse().getContentType()).isEqualTo("application/pdf");
        assertThat(r.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
        return r.getResponse().getContentAsByteArray();
    }

    @Test
    void content() throws Exception {
        residentWorld("BA");
        String feb = billId(flat, YearMonth.of(2027, 2));
        MvcResult r = api.get(admin, "/api/v1/bills/" + feb + "/pdf").andExpect(status().isOk()).andReturn();
        String number = owner.queryForObject("select bill_number from bill where id = ?::uuid", String.class, feb);
        assertThat(r.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION)).contains("Bill-" + number.replace('/', '-') + ".pdf");
        String t = PdfText.of(r.getResponse().getContentAsByteArray());
        // February: 3,837.50 and 12.02 late fee for January; nothing paid yet
        assertThat(t).contains(number).contains("BA-1").contains("Late fee").contains("₹12.02").contains("₹3,849.52").contains("Outstanding as on").contains("IST");
        String mine = PdfText.of(pdf(as(newOwner), "/api/v1/my-bills/" + feb + "/pdf"));
        assertThat(mine).contains(number).contains("₹3,849.52");
    }

    @Test
    void ruleInWords() throws Exception {
        residentWorld("BB");
        String t = PdfText.of(pdf(admin, "/api/v1/bills/" + billId(flat, YearMonth.of(2027, 2)) + "/pdf"));
        assertThat(t).contains("simple interest 12.00 % a year");
        String dec = PdfText.of(pdf(admin, "/api/v1/bills/" + billId(flat, YearMonth.of(2026, 12)) + "/pdf"));
        assertThat(dec).contains("simple interest 12.00 % a year");
    }

    @Test
    void cancelledAndAccess() throws Exception {
        residentWorld("BC");
        String feb = billId(flat, YearMonth.of(2027, 2));
        api.post(admin, "/api/v1/bills/" + feb + "/cancel", "{\"reason\":\"Wrong flat\",\"version\":0}").andExpect(status().isOk());
        assertThat(pdf(admin, "/api/v1/bills/" + feb + "/pdf")).isNotEmpty();
        // a resident: not found for a bill he may not see, forbidden on the committee address, 401 without a login
        api.get(as(newOwner), "/api/v1/my-bills/" + billId(flat, YearMonth.of(2026, 12)) + "/pdf").andExpect(status().isNotFound());
        api.get(as(newOwner), "/api/v1/bills/" + feb + "/pdf").andExpect(status().isForbidden());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/bills/" + feb + "/pdf")).andExpect(status().isUnauthorized());
    }
}
