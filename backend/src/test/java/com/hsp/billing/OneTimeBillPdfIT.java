package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.pdf.PdfText;
import com.hsp.common.security.Role;
import com.hsp.people.entity.Member;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MvcResult;

/** F-006 AC-6.4, design 5.7: the PDF of a one-time bill. */
class OneTimeBillPdfIT extends OneTimeSupport {

    private byte[] pdf(String bill) throws Exception {
        return api.get(admin, "/api/v1/bills/" + bill + "/pdf").andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
    }

    private String issued(String title, String category, String description) throws Exception {
        return oneTimeBill(charges.issueId(admin, ChargesApi.form(title, category, description, "FIXED_PER_FLAT", "\"10000.00\"", "ALL_FLATS", List.of(), DUE)), flats.get(0));
    }

    @Test
    void content() throws Exception {
        society("PA", 1, "500.00", TODAY, YearMonth.of(2027, 1), interest("12.00", 0));
        useCharges();
        owner.update("update billing_settings set bill_note = 'Pay by UPI' where society_id = ?", societyId());
        Member o = BillsApiSupport.person(login, admin, "Asha Patil", Role.OWNER);
        BillsApiSupport.addOwner(api, admin, flats.get(0), o);
        String bill = issued("Lift repair contribution", "REPAIRS", "Decided in the SGM");
        pay(flats.get(0), "4000.00", "UPI0000PA01");
        MvcResult r = api.get(admin, "/api/v1/bills/" + bill + "/pdf").andExpect(status().isOk()).andReturn();
        String number = owner.queryForObject("select bill_number from bill where id = ?::uuid", String.class, bill);
        assertThat(r.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION)).contains("Bill-" + number.replace('/', '-') + ".pdf");
        String t = PdfText.of(r.getResponse().getContentAsByteArray());
        assertThat(t).contains("One-time charge").contains("Bill number " + number).contains("Charge Lift repair contribution").contains("Category Repairs and works").contains("Charge date 23-Dec-2026").contains("Due date 07-Jan-2027")
                .contains("Flat PA-1").contains("Billed to Asha Patil").contains("Lift repair contribution fixed ₹10,000.00").contains("Total ₹10,000.00").contains("simple interest 12.00 % a year")
                .contains("Paid ₹4,000.00").contains("₹6,000.00").contains("Decided in the SGM").contains("Pay by UPI")
                .doesNotContain("Maintenance bill").doesNotContain("Bill date").doesNotContain("null");
        assertThat(t.indexOf("Decided in the SGM")).as("the description, then the society note").isLessThan(t.indexOf("Pay by UPI"));
        // the resident gets the same document
        String mine = PdfText.of(api.get(login.login(o, "WEB"), "/api/v1/my-bills/" + bill + "/pdf").andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray());
        assertThat(mine).isEqualTo(t);
    }

    @Test
    void cancelled() throws Exception {
        society("PB", 1, "500.00", TODAY, YearMonth.of(2027, 1), OFF);
        useCharges();
        String bill = issued("Lift repair", "OTHER", null);
        byte[] before = pdf(bill);
        api.post(admin, "/api/v1/bills/" + bill + "/cancel", "{\"reason\":\"Issued by mistake\",\"version\":0}").andExpect(status().isOk());
        byte[] after = pdf(bill);
        assertThat(PdfText.of(before)).doesNotContain("CANCELLED");
        assertThat(PdfText.of(after)).contains("Category Other").contains("Charge Lift repair").contains("CANCELLED");
    }

    /** Title and description are printed as typed: markup, entities and placeholders are text. */
    @Test
    void hostileText() throws Exception {
        society("PC", 1, "500.00", TODAY, YearMonth.of(2027, 1), OFF);
        useCharges();
        String t = PdfText.of(pdf(issued("<b>A & B</b> &lt; {flat} $1", "FINE", "<img src=http://example.com/x> javascript:alert(1)")));
        assertThat(t).contains("<b>A & B</b> &lt; {flat} $1").contains("<img src=http://example.com/x> javascript:alert(1)").contains("Category Fine / penalty");
    }

    @Test
    void devanagari() throws Exception {
        society("PD", 1, "500.00", TODAY, YearMonth.of(2027, 1), OFF);
        useCharges();
        String t = PdfText.of(pdf(issued("गणपती वर्गणी", "EVENT", "सर्वसाधारण सभा")));
        assertThat(t).doesNotContain("?").contains("गण").contains("Category Event or festival").contains("₹10,000.00");
    }
}
