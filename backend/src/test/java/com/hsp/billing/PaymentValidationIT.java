package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** F-005 AC-3.4, 3.5 (design 3.2 and 10.3): every rule of the payment form, with its limits on both sides. */
class PaymentValidationIT extends AbstractIntegrationTest {

    static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));
    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    final JdbcTemplate owner = OwnerJdbc.template();

    LoggedIn admin;
    PaymentsApi api;
    String flat;

    void society(String wing) throws Exception {
        admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        api = new PaymentsApi(mvc);
        flat = api.flat(admin, api.wing(admin, wing), "1");
    }

    int saved() {
        return owner.queryForObject("select count(*) from payment where society_id = ?", Integer.class, admin.society().getId());
    }

    ResultActions upi(String amount, LocalDate on, String ref) throws Exception {
        return api.pay(admin, PaymentsApi.form(flat, amount, "UPI", on, ref, null, null, null, "Asha Patil", null));
    }

    void rejected(ResultActions r, String field, String key) throws Exception {
        r.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED")).andExpect(jsonPath("$.fieldErrors[?(@.field=='" + field + "')].messageKey").value(key));
    }

    @Test
    void amountLimits() throws Exception {
        society("VA");
        for (String bad : new String[] {"0.00", "0.001", "-5.00", "10000000.00", "1e8"}) {
            int before = saved();
            api.pay(admin, PaymentsApi.upi(flat, bad, "AMT" + bad.hashCode())).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[?(@.field=='amount')]").exists());
            assertThat(saved()).as("nothing saved for " + bad).isEqualTo(before);
        }
        upi("0.01", TODAY, "AMOUNT000001").andExpect(status().isCreated());
        upi("9999999.99", TODAY, "AMOUNT000002").andExpect(status().isCreated());
        api.pay(admin, PaymentsApi.upi(flat, null, "AMOUNT000003")).andExpect(status().isBadRequest());
    }

    @Test
    void cashLimit() throws Exception {
        society("VB");
        api.pay(admin, PaymentsApi.form(flat, "199999.99", "CASH", TODAY, null, null, null, null, "Asha", null)).andExpect(status().isCreated());
        rejected(api.pay(admin, PaymentsApi.form(flat, "200000.00", "CASH", TODAY, null, null, null, null, "Asha", null)), "amount", "validation.cashLimit");
        // the same amount by UPI is fine
        upi("200000.00", TODAY, "BIGUPI000001").andExpect(status().isCreated());
    }

    @Test
    void receivedOnLimits() throws Exception {
        society("VC");
        upi("10.00", TODAY, "DATE00000001").andExpect(status().isCreated());
        upi("10.00", TODAY.minusDays(365), "DATE00000002").andExpect(status().isCreated());
        rejected(upi("10.00", TODAY.plusDays(1), "DATE00000003"), "receivedOn", "validation.dateFuture");
        rejected(upi("10.00", TODAY.minusDays(366), "DATE00000004"), "receivedOn", "validation.receivedTooOld");
    }

    @Test
    void referenceRules() throws Exception {
        society("VD");
        upi("10.00", TODAY, "abc123").andExpect(status().isCreated()).andExpect(jsonPath("$.payment.reference").value("ABC123"));
        upi("10.00", TODAY, "A".repeat(35)).andExpect(status().isCreated());
        rejected(upi("10.00", TODAY, "ABC12"), "reference", "validation.reference");
        rejected(upi("10.00", TODAY, "A".repeat(36)), "reference", "validation.reference");
        rejected(upi("10.00", TODAY, "ABC 123 456"), "reference", "validation.reference");
        rejected(upi("10.00", TODAY, "ABC-123456"), "reference", "validation.reference");
        rejected(upi("10.00", TODAY, null), "reference", "validation.required");
        rejected(api.pay(admin, PaymentsApi.form(flat, "10.00", "BANK_TRANSFER", TODAY, "  ", null, null, null, "Asha", null)), "reference", "validation.required");
    }

    @Test
    void chequeRules() throws Exception {
        society("VE");
        String ok = PaymentsApi.form(flat, "10.00", "CHEQUE", TODAY, null, "000123", TODAY, "State Bank", "Asha", null);
        api.pay(admin, ok).andExpect(status().isCreated()).andExpect(jsonPath("$.payment.chequeNumber").value("000123"));
        rejected(api.pay(admin, ok.replace("\"000123\"", "\"00123\"").replace("State Bank", "Bank A")), "chequeNumber", "validation.chequeNumber");
        rejected(api.pay(admin, ok.replace("\"000123\"", "\"0001234\"").replace("State Bank", "Bank B")), "chequeNumber", "validation.chequeNumber");
        rejected(api.pay(admin, ok.replace("\"000123\"", "null")), "chequeNumber", "validation.required");
        // cheque date: the day of receipt, one day after, exactly 3 months before, one day more
        api.pay(admin, PaymentsApi.form(flat, "10.00", "CHEQUE", TODAY, null, "000124", TODAY.minusMonths(3), "State Bank", "Asha", null)).andExpect(status().isCreated());
        rejected(api.pay(admin, PaymentsApi.form(flat, "10.00", "CHEQUE", TODAY, null, "000125", TODAY.minusMonths(3).minusDays(1), "State Bank", "Asha", null)), "chequeDate", "validation.chequeDate");
        rejected(api.pay(admin, PaymentsApi.form(flat, "10.00", "CHEQUE", TODAY.minusDays(1), null, "000126", TODAY, "State Bank", "Asha", null)), "chequeDate", "validation.chequeDate");
        rejected(api.pay(admin, PaymentsApi.form(flat, "10.00", "CHEQUE", TODAY, null, "000127", null, "State Bank", "Asha", null)), "chequeDate", "validation.required");
        rejected(api.pay(admin, PaymentsApi.form(flat, "10.00", "CHEQUE", TODAY, null, "000128", TODAY, null, "Asha", null)), "bankName", "validation.required");
        rejected(api.pay(admin, PaymentsApi.form(flat, "10.00", "CHEQUE", TODAY, null, "000129", TODAY, "X", "Asha", null)), "bankName", "validation.size");
    }

    @Test
    void aFieldOfAnotherModeIsRefused() throws Exception {
        society("VF");
        rejected(api.pay(admin, PaymentsApi.form(flat, "10.00", "CASH", TODAY, "ABC123456", null, null, null, "Asha", null)), "reference", "validation.fieldNotForMode");
        rejected(api.pay(admin, PaymentsApi.form(flat, "10.00", "UPI", TODAY, "ABC123456", "000123", null, null, "Asha", null)), "chequeNumber", "validation.fieldNotForMode");
        rejected(api.pay(admin, PaymentsApi.form(flat, "10.00", "CHEQUE", TODAY, "ABC123456", "000123", TODAY, "Bank", "Asha", null)), "reference", "validation.fieldNotForMode");
        rejected(api.pay(admin, PaymentsApi.form(flat, "10.00", "BANK_TRANSFER", TODAY, "ABC123456", null, null, "Bank", "Asha", null)), "bankName", "validation.fieldNotForMode");
    }

    @Test
    void payerRemarkAndFlat() throws Exception {
        society("VG");
        api.pay(admin, PaymentsApi.form(flat, "10.00", "CASH", TODAY, null, null, null, null, "A", null)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[?(@.field=='receivedFrom')]").exists());
        api.pay(admin, PaymentsApi.form(flat, "10.00", "CASH", TODAY, null, null, null, null, null, null)).andExpect(status().isBadRequest());
        api.pay(admin, PaymentsApi.form(flat, "10.00", "CASH", TODAY, null, null, null, null, "Asha", "x".repeat(201))).andExpect(status().isBadRequest());
        // line breaks, control characters and right-to-left marks are refused (design 11.4)
        for (String bad : new String[] {"Asha\\nPatil", "Asha\\u0007", "Asha\\u202Epatil", "Asha\\u200Fpatil"}) {
            api.pay(admin, PaymentsApi.form(flat, "10.00", "CASH", TODAY, null, null, null, null, bad, null)).andExpect(status().isBadRequest());
        }
        // texts of AC-13.4 are valid input
        api.pay(admin, PaymentsApi.form(flat, "10.00", "CASH", TODAY, null, null, null, null, "<b>A & B</b>", "<img src=\\\"http://example.com/x\\\"> &lt; %s ${x} \\\\ =1+1")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.payment.receivedFrom").value("<b>A & B</b>"));
        // an unknown flat, a deleted flat and another society's flat give a field error
        rejected(api.pay(admin, PaymentsApi.form(UUID.randomUUID().toString(), "10.00", "CASH", TODAY, null, null, null, null, "Asha", null)), "flatId", "validation.flatNotFound");
        LoggedIn other = login.active(Set.of(Role.SOCIETY_ADMIN));
        String foreign = api.flat(other, api.wing(other, "VH"), "1");
        rejected(api.pay(admin, PaymentsApi.form(foreign, "10.00", "CASH", TODAY, null, null, null, null, "Asha", null)), "flatId", "validation.flatNotFound");
        assertThat(owner.queryForObject("select count(*) from payment where flat_id = ?::uuid", Integer.class, foreign)).isZero();
    }

    @Test
    void everyErrorIsListedAtOnce() throws Exception {
        society("VI");
        api.pay(admin, PaymentsApi.form(flat, "200000.00", "CASH", TODAY.plusDays(2), "ABC123456", "000123", null, null, "Asha", null)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.length()").value(4));
    }

    @Test
    void extraFieldsHaveNoEffect() throws Exception {
        society("VJ");
        String body = PaymentsApi.upi(flat, "10.00", "EXTRA0000001");
        String evil = body.substring(0, body.length() - 1) + ",\"status\":\"REVERSED\",\"receiptNumber\":\"R/9999-00/000001\",\"societyId\":\"" + UUID.randomUUID() + "\",\"recordedByName\":\"Mallory\",\"receiptDate\":\"2001-01-01\"}";
        int code = api.pay(admin, evil).andReturn().getResponse().getStatus();
        if (code == 201) {
            assertThat(owner.queryForObject("select status || '|' || recorded_by_name || '|' || receipt_date from payment where flat_id = ?::uuid", String.class, flat))
                    .doesNotContain("REVERSED").doesNotContain("Mallory").doesNotContain("2001");
            assertThat(owner.queryForObject("select society_id from payment where flat_id = ?::uuid", UUID.class, flat)).isEqualTo(admin.society().getId());
        } else {
            assertThat(code).isEqualTo(400);
            assertThat(saved()).isZero();
        }
    }
}
