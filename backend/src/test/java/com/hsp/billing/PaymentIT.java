package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** F-005 US-3, US-6 (AC-3.1 to 3.3, 3.6, 3.9, 3.10, 9.4): the account, the preview, recording, duplicates, advance. */
class PaymentIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    final JdbcTemplate owner = OwnerJdbc.template();

    record S(LoggedIn admin, PaymentsApi api, String f1, String f2) {}

    /** Two flats of ₹2,337.50 per bill; bills of this month are made when {@code billed}. */
    S society(String wing, boolean billed) throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        PaymentsApi api = new PaymentsApi(mvc);
        String w = api.wing(admin, wing);
        String f1 = api.flat(admin, w, "1");
        String f2 = api.flat(admin, w, "2");
        api.head(admin, "Maintenance", "PER_SQFT", "ALL_FLATS", 1, "2.75", null, null);
        BillsApiSupport.settings(api, admin);
        if (billed) {
            BillsApiSupport.generate(api, admin);
        }
        return new S(admin, api, f1, f2);
    }

    BigDecimal dec(String sql, Object... args) {
        return owner.queryForObject(sql, BigDecimal.class, args);
    }

    @Test
    void accountOfAFlatShowsDuesOverdueAndAdvance() throws Exception {
        S s = society("PA", true);
        s.api().get(s.admin(), "/api/v1/flat-accounts/" + s.f1()).andExpect(status().isOk()).andExpect(jsonPath("$.flatLabel").value("PA-1")).andExpect(jsonPath("$.totalDues").value("2337.50"))
                .andExpect(jsonPath("$.overdueAmount").value("0.00")).andExpect(jsonPath("$.advance").value("0.00")).andExpect(jsonPath("$.daysOverdue").value(0))
                .andExpect(jsonPath("$.dues.length()").value(1)).andExpect(jsonPath("$.dues[0].kind").value("BILL")).andExpect(jsonPath("$.dues[0].outstanding").value("2337.50"))
                .andExpect(jsonPath("$.dues[0].overdue").value(false)).andExpect(jsonPath("$.dues[0].billNumber").isNotEmpty());
        // an overdue bill (the due date is yesterday) counts from the next day (AC-9.5)
        owner.update("update flat_due set due_date = (now() at time zone 'Asia/Kolkata')::date - 1 where flat_id = ?::uuid", s.f1());
        s.api().get(s.admin(), "/api/v1/flat-accounts/" + s.f1()).andExpect(jsonPath("$.overdueAmount").value("2337.50")).andExpect(jsonPath("$.daysOverdue").value(1))
                .andExpect(jsonPath("$.dues[0].overdue").value(true));
        owner.update("update flat_due set due_date = (now() at time zone 'Asia/Kolkata')::date where flat_id = ?::uuid", s.f1());
        s.api().get(s.admin(), "/api/v1/flat-accounts/" + s.f1()).andExpect(jsonPath("$.overdueAmount").value("0.00")).andExpect(jsonPath("$.dues[0].overdue").value(false));
        s.api().get(s.admin(), "/api/v1/flat-accounts/" + UUID.randomUUID()).andExpect(status().isNotFound());
    }

    @Test
    void previewEqualsTheLaterResultAndSavesNothing() throws Exception {
        S s = society("PB", true);
        String body = "{\"flatId\":\"" + s.f1() + "\",\"amount\":\"3000.00\"}";
        String preview = s.api().post(s.admin(), "/api/v1/payments/preview", body).andExpect(status().isOk()).andExpect(jsonPath("$.allocations.length()").value(2))
                .andExpect(jsonPath("$.allocations[0].kind").value("BILL")).andExpect(jsonPath("$.allocations[0].amount").value("2337.50"))
                .andExpect(jsonPath("$.allocations[0].outstandingAfter").value("0.00")).andExpect(jsonPath("$.allocations[1].kind").value("ADVANCE"))
                .andExpect(jsonPath("$.allocations[1].amount").value("662.50")).andExpect(jsonPath("$.advance").value("662.50")).andExpect(jsonPath("$.duesAfter").value("0.00"))
                .andReturn().getResponse().getContentAsString();
        assertThat(owner.queryForObject("select count(*) from payment where flat_id = ?::uuid", Integer.class, s.f1())).isZero();
        s.api().post(s.admin(), "/api/v1/payments/preview", "{\"flatId\":\"" + s.f1() + "\",\"amount\":\"1000.00\"}").andExpect(jsonPath("$.allocations.length()").value(1))
                .andExpect(jsonPath("$.allocations[0].outstandingAfter").value("1337.50")).andExpect(jsonPath("$.advance").value("0.00")).andExpect(jsonPath("$.duesAfter").value("1337.50"));
        s.api().pay(s.admin(), PaymentsApi.upi(s.f1(), "3000.00", "UPI0000001")).andExpect(status().isCreated()).andExpect(jsonPath("$.payment.receiptAllocations.length()").value(2))
                .andExpect(jsonPath("$.payment.receiptAllocations[0].amount").value("2337.50")).andExpect(jsonPath("$.payment.receiptAllocations[1].kind").value("ADVANCE"))
                .andExpect(jsonPath("$.payment.receiptAllocations[1].amount").value("662.50"));
        assertThat(preview).contains("662.50");
        s.api().post(s.admin(), "/api/v1/payments/preview", "{\"flatId\":\"" + UUID.randomUUID() + "\",\"amount\":\"1000.00\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("flatId"));
    }

    @Test
    void recordUpiGivesAReceiptNumberAndSettlesTheBill() throws Exception {
        S s = society("PC", true);
        String year = com.hsp.common.time.FinancialYear.of(LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")));
        s.api().pay(s.admin(), PaymentsApi.upi(s.f1(), "2000.00", "434512345678")).andExpect(status().isCreated()).andExpect(jsonPath("$.payment.receiptNumber").value("R/" + year + "/000001"))
                .andExpect(jsonPath("$.payment.status").value("RECORDED")).andExpect(jsonPath("$.payment.flatLabel").value("PC-1")).andExpect(jsonPath("$.payment.amount").value("2000.00"))
                .andExpect(jsonPath("$.payment.reference").value("434512345678")).andExpect(jsonPath("$.payment.recordedByName").isNotEmpty())
                .andExpect(jsonPath("$.payment.receiptAllocations[0].amount").value("2000.00")).andExpect(jsonPath("$.payment.currentUse[0].amount").value("2000.00"))
                .andExpect(jsonPath("$.payment.version").value(0)).andExpect(jsonPath("$.lateFeeHints.length()").value(0));
        assertThat(dec("select outstanding from flat_due where flat_id = ?::uuid", s.f1())).isEqualByComparingTo("337.50");
        s.api().pay(s.admin(), PaymentsApi.upi(s.f1(), "337.50", "434512345679")).andExpect(status().isCreated()).andExpect(jsonPath("$.payment.receiptNumber").value("R/" + year + "/000002"));
        s.api().get(s.admin(), "/api/v1/flat-accounts/" + s.f1()).andExpect(jsonPath("$.totalDues").value("0.00")).andExpect(jsonPath("$.dues.length()").value(0));
        // the receipt copies the society and the recorder, and the text of the flat (AC-13.2)
        assertThat(owner.queryForObject("select society_name from payment where flat_id = ?::uuid order by number_in_year limit 1", String.class, s.f1())).isNotBlank();
    }

    @Test
    void noDuesGivesAnAdvanceNeverANegativeDue() throws Exception {
        S s = society("PD", false);
        s.api().pay(s.admin(), PaymentsApi.upi(s.f1(), "1500.00", "ADV0000001")).andExpect(status().isCreated()).andExpect(jsonPath("$.payment.receiptAllocations.length()").value(1))
                .andExpect(jsonPath("$.payment.receiptAllocations[0].kind").value("ADVANCE")).andExpect(jsonPath("$.payment.receiptAllocations[0].amount").value("1500.00"));
        s.api().get(s.admin(), "/api/v1/flat-accounts/" + s.f1()).andExpect(jsonPath("$.advance").value("1500.00")).andExpect(jsonPath("$.totalDues").value("0.00"));
        BillsApiSupport.generate(s.api(), s.admin());
        s.api().get(s.admin(), "/api/v1/flat-accounts/" + s.f1()).andExpect(jsonPath("$.advance").value("0.00")).andExpect(jsonPath("$.totalDues").value("837.50"));
        assertThat(owner.queryForObject("select count(*) from flat_due where flat_id = ?::uuid and outstanding < 0", Integer.class, s.f1())).isZero();
    }

    @Test
    void duesChangedAfterThePreviewAreUsedAsTheyAreAtSaving() throws Exception {
        S s = society("PE", true);
        String preview = "{\"flatId\":\"" + s.f1() + "\",\"amount\":\"2000.00\"}";
        s.api().post(s.admin(), "/api/v1/payments/preview", preview).andExpect(jsonPath("$.allocations[0].outstandingAfter").value("337.50"));
        s.api().pay(s.admin(), PaymentsApi.upi(s.f1(), "2000.00", "FIRST000001")).andExpect(status().isCreated());
        // somebody else paid in the meantime: the same 2,000.00 now settles the 337.50 left and the rest is advance
        s.api().pay(s.admin(), PaymentsApi.upi(s.f1(), "2000.00", "SECOND00001")).andExpect(status().isCreated()).andExpect(jsonPath("$.payment.receiptAllocations[0].amount").value("337.50"))
                .andExpect(jsonPath("$.payment.receiptAllocations[1].kind").value("ADVANCE")).andExpect(jsonPath("$.payment.receiptAllocations[1].amount").value("1662.50"));
    }

    @Test
    void aSecondPaymentWithTheSameReferenceAsksForConfirmation() throws Exception {
        S s = society("PF", true);
        s.api().pay(s.admin(), PaymentsApi.upi(s.f1(), "100.00", "SAMEREF1234")).andExpect(status().isCreated());
        // lower case and spaces are cleaned before the comparison
        s.api().pay(s.admin(), PaymentsApi.upi(s.f2(), "100.00", " sameref1234 ")).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PAYMENT_REFERENCE_USED"))
                .andExpect(jsonPath("$.receiptNumber").isNotEmpty()).andExpect(jsonPath("$.flatLabel").value("PF-1")).andExpect(jsonPath("$.paymentId").isNotEmpty());
        assertThat(owner.queryForObject("select count(*) from payment where society_id = ?", Integer.class, s.admin().society().getId())).isEqualTo(1);
        // confirmed: saved
        s.api().pay(s.admin(), PaymentsApi.upi(s.f2(), "100.00", "SAMEREF1234").replace("\"confirmDuplicateReference\":false", "\"confirmDuplicateReference\":true")).andExpect(status().isCreated());
        // UPI and bank transfer are one space of references (F-012.1 C-14); a bank statement shows both the same way
        String transfer = PaymentsApi.form(s.f1(), "100.00", "BANK_TRANSFER", LocalDate.now(), "SAMEREF1234", null, null, null, "Asha", null);
        s.api().pay(s.admin(), transfer).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PAYMENT_REFERENCE_USED")).andExpect(jsonPath("$.flatLabel").value("PF-1"));
        s.api().pay(s.admin(), transfer.replace("\"confirmDuplicateReference\":false", "\"confirmDuplicateReference\":true")).andExpect(status().isCreated());
    }

    @Test
    void aReversedPaymentDoesNotBlockItsReferenceAndChequesCompareNumberAndBank() throws Exception {
        S s = society("PG", true);
        String id = s.api().paymentId(s.admin(), s.f1(), "100.00", "REVERSED001");
        s.api().post(s.admin(), "/api/v1/payments/" + id + "/reverse", "{\"kind\":\"PAYMENT_FAILED\",\"reason\":\"Payment failed\",\"version\":0}").andExpect(status().isOk());
        s.api().pay(s.admin(), PaymentsApi.upi(s.f1(), "100.00", "REVERSED001")).andExpect(status().isCreated());
        LocalDate today = LocalDate.now();
        String cheque = PaymentsApi.form(s.f1(), "100.00", "CHEQUE", today, null, "000123", today, "State Bank", "Asha", null);
        s.api().pay(s.admin(), cheque).andExpect(status().isCreated());
        s.api().pay(s.admin(), cheque.replace("State Bank", "STATE BANK")).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PAYMENT_REFERENCE_USED"));
        s.api().pay(s.admin(), cheque.replace("State Bank", "Other Bank")).andExpect(status().isCreated());
    }
}
