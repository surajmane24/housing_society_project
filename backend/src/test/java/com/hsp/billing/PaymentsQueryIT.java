package com.hsp.billing;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

/** F-005 US-6 (AC-6.1 to 6.3): the payments list with filters, order, totals without reversed payments, and the details. */
class PaymentsQueryIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;

    @Test
    void listFiltersOrderAndTotals() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        PaymentsApi api = new PaymentsApi(mvc);
        String wa = api.wing(admin, "QA");
        String wb = api.wing(admin, "QB");
        String f1 = api.flat(admin, wa, "1");
        String f2 = api.flat(admin, wb, "7");
        LocalDate today = LocalDate.now();
        String p1 = api.paymentId(admin, f1, "100.00", "QUERY0000001");
        String p2 = PaymentsApi.read(api.pay(admin, PaymentsApi.form(f2, "250.50", "CHEQUE", today.minusDays(5), null, "000777", today.minusDays(5), "State Bank", "Meera Joshi", null))
                .andExpect(status().isCreated()), "$.payment.id");
        String p3 = PaymentsApi.read(api.pay(admin, PaymentsApi.form(f1, "40.00", "CASH", today.minusDays(2), null, null, null, null, "Asha", "for the sports day")).andExpect(status().isCreated()), "$.payment.id");
        api.post(admin, "/api/v1/payments/" + p3 + "/reverse", "{\"kind\":\"ENTERED_BY_MISTAKE\",\"reason\":\"Wrong flat\",\"version\":0}").andExpect(status().isOk());
        // default order: receipt number, newest first; totals leave the reversed payment out
        api.get(admin, "/api/v1/payments").andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(3)).andExpect(jsonPath("$.liveCount").value(2)).andExpect(jsonPath("$.liveTotal").value("350.50"))
                .andExpect(jsonPath("$.items[0].id").value(p3)).andExpect(jsonPath("$.items[0].status").value("REVERSED")).andExpect(jsonPath("$.items[2].id").value(p1));
        api.get(admin, "/api/v1/payments?sort=amount,asc").andExpect(jsonPath("$.items[0].amount").value("40.00")).andExpect(jsonPath("$.items[2].amount").value("250.50"));
        api.get(admin, "/api/v1/payments?mode=CHEQUE").andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].id").value(p2)).andExpect(jsonPath("$.items[0].reference").value("000777"));
        api.get(admin, "/api/v1/payments?status=REVERSED").andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.liveCount").value(0)).andExpect(jsonPath("$.liveTotal").value("0.00"));
        api.get(admin, "/api/v1/payments?wingId=" + PaymentsApi.read(api.get(admin, "/api/v1/flats/" + f2), "$.wing.id")).andExpect(jsonPath("$.totalItems").value(1));
        api.get(admin, "/api/v1/payments?flatId=" + f1).andExpect(jsonPath("$.totalItems").value(2));
        api.get(admin, "/api/v1/payments?receivedFrom=" + today.minusDays(5) + "&receivedTo=" + today.minusDays(3)).andExpect(jsonPath("$.totalItems").value(1));
        api.get(admin, "/api/v1/payments?receivedFrom=" + today.minusDays(5) + "&receivedTo=" + today.minusDays(5)).andExpect(jsonPath("$.totalItems").value(1));
        // search: flat label, receipt number, reference, cheque number (case does not matter)
        api.get(admin, "/api/v1/payments?search=qb-7").andExpect(jsonPath("$.totalItems").value(1));
        api.get(admin, "/api/v1/payments?search=query0000001").andExpect(jsonPath("$.totalItems").value(1));
        api.get(admin, "/api/v1/payments?search=000777").andExpect(jsonPath("$.totalItems").value(1));
        api.get(admin, "/api/v1/payments?search=000002").andExpect(jsonPath("$.totalItems").value(1));
        api.get(admin, "/api/v1/payments?search=%25").andExpect(jsonPath("$.totalItems").value(0));
        api.get(admin, "/api/v1/payments?page=0&size=2").andExpect(jsonPath("$.items.length()").value(2)).andExpect(jsonPath("$.totalItems").value(3));
        api.get(admin, "/api/v1/payments?sort=reference,asc").andExpect(status().isBadRequest());
    }

    @Test
    void receiptAllocationAndCurrentUseAreTwoThings() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        PaymentsApi api = new PaymentsApi(mvc);
        String flat = api.flat(admin, api.wing(admin, "QC"), "1");
        api.head(admin, "Maintenance", "PER_SQFT", "ALL_FLATS", 1, "2.75", null, null);
        BillsApiSupport.settings(api, admin);
        BillsApiSupport.generate(api, admin);
        String first = api.paymentId(admin, flat, "1000.00", "DETAIL000001");
        String second = api.paymentId(admin, flat, "2000.00", "DETAIL000002");
        // the second payment: 1,337.50 settles the bill, 662.50 is advance; both are on the receipt AND still where they are now
        api.get(admin, "/api/v1/payments/" + second).andExpect(jsonPath("$.receiptAllocations.length()").value(2)).andExpect(jsonPath("$.receiptAllocations[0].amount").value("1337.50"))
                .andExpect(jsonPath("$.receiptAllocations[1].kind").value("ADVANCE")).andExpect(jsonPath("$.receiptAllocations[1].amount").value("662.50"))
                .andExpect(jsonPath("$.currentUse[0].amount").value("1337.50")).andExpect(jsonPath("$.currentUse[1].amount").value("662.50"));
        // the first payment is reversed: the receipt of the second does not change, its money is used where it is needed
        api.post(admin, "/api/v1/payments/" + first + "/reverse", "{\"kind\":\"PAYMENT_FAILED\",\"reason\":\"Payment failed\",\"version\":0}").andExpect(status().isOk());
        api.get(admin, "/api/v1/payments/" + second).andExpect(jsonPath("$.receiptAllocations[0].amount").value("1337.50")).andExpect(jsonPath("$.receiptAllocations[1].amount").value("662.50"))
                .andExpect(jsonPath("$.currentUse.length()").value(1)).andExpect(jsonPath("$.currentUse[0].amount").value("2000.00"));
    }
}
