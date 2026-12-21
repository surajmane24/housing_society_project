package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.math.BigDecimal;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** F-005 US-5 (AC-5.1 to 5.5): reversal reopens the dues, uses other advance at once, is done once, and a payment can never be edited. */
class PaymentReversalIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    final JdbcTemplate owner = OwnerJdbc.template();

    String flat;
    LoggedIn admin;
    PaymentsApi api;

    void society(String wing, boolean billed) throws Exception {
        admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        api = new PaymentsApi(mvc);
        String w = api.wing(admin, wing);
        flat = api.flat(admin, w, "1");
        api.head(admin, "Maintenance", "PER_SQFT", "ALL_FLATS", 1, "2.75", null, null);
        BillsApiSupport.settings(api, admin);
        if (billed) {
            BillsApiSupport.generate(api, admin);
        }
    }

    BigDecimal dec(String sql) {
        return owner.queryForObject(sql, BigDecimal.class, flat);
    }

    static String reverseBody(String kind, String reason, long version) {
        return "{\"kind\":\"" + kind + "\",\"reason\":\"" + reason + "\",\"version\":" + version + "}";
    }

    @Test
    void reversalReopensTheDuesAndTheReceiptStaysAsItWas() throws Exception {
        society("RA", true);
        String id = api.paymentId(admin, flat, "2000.00", "REV000000001");
        assertThat(dec("select outstanding from flat_due where flat_id = ?::uuid")).isEqualByComparingTo("337.50");
        api.post(admin, "/api/v1/payments/" + id + "/reverse", reverseBody("PAYMENT_FAILED", "Cheque bounced", 0)).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REVERSED"))
                .andExpect(jsonPath("$.reversal.kind").value("PAYMENT_FAILED")).andExpect(jsonPath("$.reversal.reason").value("Cheque bounced")).andExpect(jsonPath("$.reversal.reversedByName").isNotEmpty())
                .andExpect(jsonPath("$.receiptAllocations[0].amount").value("2000.00")).andExpect(jsonPath("$.currentUse.length()").value(0));
        assertThat(dec("select outstanding from flat_due where flat_id = ?::uuid")).isEqualByComparingTo("2337.50");
        assertThat(owner.queryForObject("select voided_at is not null from flat_credit where flat_id = ?::uuid", Boolean.class, flat)).isTrue();
        // the allocation is released, not deleted
        assertThat(owner.queryForObject("select release_reason from money_allocation where flat_id = ?::uuid", String.class, flat)).isEqualTo("PAYMENT_REVERSED");
        api.get(admin, "/api/v1/payments/" + id).andExpect(jsonPath("$.status").value("REVERSED")).andExpect(jsonPath("$.receiptAllocations[0].amount").value("2000.00"));
        api.get(admin, "/api/v1/flat-accounts/" + flat).andExpect(jsonPath("$.totalDues").value("2337.50"));
        // reasons: the kind "entered by mistake" works the same way
        String second = api.paymentId(admin, flat, "100.00", "REV000000002");
        api.post(admin, "/api/v1/payments/" + second + "/reverse", reverseBody("ENTERED_BY_MISTAKE", "Wrong flat", 0)).andExpect(status().isOk()).andExpect(jsonPath("$.reversal.kind").value("ENTERED_BY_MISTAKE"));
    }

    @Test
    void otherAdvanceIsUsedForTheReopenedDues() throws Exception {
        society("RB", false);
        String adv = api.paymentId(admin, flat, "5000.00", "REV000000003");
        BillsApiSupport.generate(api, admin); // the bill of 2,337.50 is settled from the advance (origin ADVANCE)
        assertThat(dec("select remaining from flat_credit where flat_id = ?::uuid")).isEqualByComparingTo("2662.50");
        String direct = api.paymentId(admin, flat, "100.00", "REV000000004"); // goes to the advance (no dues)
        assertThat(dec("select sum(remaining) from flat_credit where flat_id = ?::uuid and voided_at is null")).isEqualByComparingTo("2762.50");
        // the advance payment is reversed: the bill needs money again and the second payment's advance is used at once (AC-5.3)
        api.post(admin, "/api/v1/payments/" + adv + "/reverse", reverseBody("PAYMENT_FAILED", "Payment failed", 0)).andExpect(status().isOk());
        assertThat(dec("select outstanding from flat_due where flat_id = ?::uuid")).isEqualByComparingTo("2237.50");
        assertThat(dec("select coalesce(sum(remaining), 0) from flat_credit where flat_id = ?::uuid and voided_at is null")).isEqualByComparingTo("0");
        api.get(admin, "/api/v1/payments/" + direct).andExpect(jsonPath("$.currentUse[0].amount").value("100.00")).andExpect(jsonPath("$.currentUse[0].kind").value("BILL"));
    }

    @Test
    void reversingTwiceAndWithAnOldVersion() throws Exception {
        society("RC", true);
        String id = api.paymentId(admin, flat, "100.00", "REV000000005");
        api.post(admin, "/api/v1/payments/" + id + "/reverse", reverseBody("PAYMENT_FAILED", "Cheque bounced", 7)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
        api.post(admin, "/api/v1/payments/" + id + "/reverse", reverseBody("PAYMENT_FAILED", "abc", 0)).andExpect(status().isBadRequest());
        api.post(admin, "/api/v1/payments/" + id + "/reverse", reverseBody("PAYMENT_FAILED", "Cheque bounced", 0)).andExpect(status().isOk());
        // the second one gets the clear message, also with a version that is now outdated (the status is checked before the version)
        api.post(admin, "/api/v1/payments/" + id + "/reverse", reverseBody("PAYMENT_FAILED", "Cheque bounced", 0)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PAYMENT_ALREADY_REVERSED"))
                .andExpect(jsonPath("$.receiptNumber").isNotEmpty());
        assertThat(owner.queryForObject("select count(*) from audit_log where society_id = ? and action = 'PAYMENT_REVERSED'", Integer.class, admin.society().getId())).isEqualTo(1);
        api.post(admin, "/api/v1/payments/" + java.util.UUID.randomUUID() + "/reverse", reverseBody("PAYMENT_FAILED", "Cheque bounced", 0)).andExpect(status().isNotFound());
    }

    @Test
    void thereIsNoWayToChangeOrDeleteAPayment() throws Exception {
        society("RD", true);
        String id = api.paymentId(admin, flat, "100.00", "REV000000006");
        String auth = admin.bearer();
        for (var req : new org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder[] {put("/api/v1/payments/" + id), patch("/api/v1/payments/" + id), delete("/api/v1/payments/" + id)}) {
            int code = mvc.perform(req.header("Authorization", auth).contentType(MediaType.APPLICATION_JSON).content("{\"amount\":\"1.00\"}")).andReturn().getResponse().getStatus();
            assertThat(code).as("no change endpoint").isIn(404, 405);
        }
        assertThat(owner.queryForObject("select amount from payment where id = ?::uuid", BigDecimal.class, id)).isEqualByComparingTo("100.00");
    }

    @Test
    void theColumnsOfAPaymentAreSetOnceExceptTheReversal() {
        java.util.Set<String> changeable = java.util.Set.of("status", "reversalKind", "reversalReason", "reversedAt", "reversedByMemberId", "updatedAt", "updatedBy", "deletedAt", "deletedBy", "version");
        for (var f : com.hsp.billing.entity.Payment.class.getDeclaredFields()) {
            var col = f.getAnnotation(jakarta.persistence.Column.class);
            if (col != null && !changeable.contains(f.getName())) {
                assertThat(col.updatable()).as("Payment.%s must be updatable = false", f.getName()).isFalse();
            }
        }
    }
}
