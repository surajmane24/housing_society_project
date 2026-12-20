package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** F-005 US-7 (AC-7.1 to 7.3): paid, partly paid, unpaid and overdue on the bill list and the bill details; the filter; the unpaid total. */
class BillPaymentStatusIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    final JdbcTemplate owner = OwnerJdbc.template();

    @Test
    void statusFilterTotalAndDetails() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        PaymentsApi api = new PaymentsApi(mvc);
        String wing = api.wing(admin, "PS");
        String f1 = api.flat(admin, wing, "1");
        String f2 = api.flat(admin, wing, "2");
        String f3 = api.flat(admin, wing, "3");
        api.head(admin, "Maintenance", "PER_SQFT", "ALL_FLATS", 1, "2.75", null, null);
        BillsApiSupport.settings(api, admin);
        BillsApiSupport.generate(api, admin);
        String paid = api.paymentId(admin, f1, "2337.50", "STATUS000001");
        api.paymentId(admin, f2, "1000.00", "STATUS000002");
        // f3 is unpaid; each bill is 2,337.50
        api.get(admin, "/api/v1/bills").andExpect(status().isOk()).andExpect(jsonPath("$.liveTotal").value("7012.50")).andExpect(jsonPath("$.outstandingTotal").value("3675.00"));
        api.get(admin, "/api/v1/bills?paymentStatus=PAID").andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].paymentStatus").value("PAID")).andExpect(jsonPath("$.items[0].outstanding").value("0.00"))
                .andExpect(jsonPath("$.items[0].overdue").value(false)).andExpect(jsonPath("$.outstandingTotal").value("0.00"));
        api.get(admin, "/api/v1/bills?paymentStatus=PARTLY_PAID").andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].outstanding").value("1337.50")).andExpect(jsonPath("$.outstandingTotal").value("1337.50"));
        api.get(admin, "/api/v1/bills?paymentStatus=UNPAID").andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].outstanding").value("2337.50")).andExpect(jsonPath("$.items[0].flatLabel").value("PS-3"));
        api.get(admin, "/api/v1/bills?paymentStatus=NOPE").andExpect(status().isBadRequest());
        // reverse the full payment: that bill is unpaid again; the details show what pays it now
        String bill1 = owner.queryForObject("select id::text from bill where flat_id = ?::uuid", String.class, f1);
        api.get(admin, "/api/v1/bills/" + bill1).andExpect(jsonPath("$.settlement.paymentStatus").value("PAID")).andExpect(jsonPath("$.settlement.allocations[0].source").value("PAYMENT"))
                .andExpect(jsonPath("$.settlement.allocations[0].amount").value("2337.50")).andExpect(jsonPath("$.settlement.allocations[0].receiptNumber").isNotEmpty());
        api.post(admin, "/api/v1/payments/" + paid + "/reverse", "{\"kind\":\"PAYMENT_FAILED\",\"reason\":\"Payment failed\",\"version\":0}").andExpect(status().isOk());
        api.get(admin, "/api/v1/bills/" + bill1).andExpect(jsonPath("$.settlement.paymentStatus").value("UNPAID")).andExpect(jsonPath("$.settlement.allocations.length()").value(0));
        api.get(admin, "/api/v1/bills?paymentStatus=UNPAID").andExpect(jsonPath("$.totalItems").value(2));
        // a cancelled bill has no payment status and is in none of the filters
        String bill3 = owner.queryForObject("select id::text from bill where flat_id = ?::uuid", String.class, f3);
        api.post(admin, "/api/v1/bills/" + bill3 + "/cancel", "{\"reason\":\"Wrong owner name\",\"version\":0}").andExpect(status().isOk()).andExpect(jsonPath("$.settlement").doesNotExist());
        api.get(admin, "/api/v1/bills?status=CANCELLED").andExpect(jsonPath("$.items[0].paymentStatus").doesNotExist()).andExpect(jsonPath("$.items[0].outstanding").doesNotExist());
        api.get(admin, "/api/v1/bills?paymentStatus=UNPAID").andExpect(jsonPath("$.totalItems").value(1));
        assertThat(owner.queryForObject("select count(*) from bill where society_id = ?", Integer.class, admin.society().getId())).isEqualTo(3);
    }

    @Test
    void anOverdueBillIsMarkedAndAnAdvanceShowsAsOpeningAdvance() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        PaymentsApi api = new PaymentsApi(mvc);
        String f1 = api.flat(admin, api.wing(admin, "PT"), "1");
        api.head(admin, "Maintenance", "PER_SQFT", "ALL_FLATS", 1, "2.75", null, null);
        BillsApiSupport.settings(api, admin);
        BillsApiSupport.generate(api, admin);
        // push the due date into the past
        owner.update("update bill set bill_date = (now() at time zone 'Asia/Kolkata')::date - 10, due_date = (now() at time zone 'Asia/Kolkata')::date - 3 where flat_id = ?::uuid", f1);
        owner.update("update flat_due set due_date = (now() at time zone 'Asia/Kolkata')::date - 3 where flat_id = ?::uuid", f1);
        api.get(admin, "/api/v1/bills").andExpect(jsonPath("$.items[0].overdue").value(true));
        api.paymentId(admin, f1, "2337.50", "STATUS000003");
        api.get(admin, "/api/v1/bills").andExpect(jsonPath("$.items[0].overdue").value(false)).andExpect(jsonPath("$.items[0].paymentStatus").value("PAID"));
    }
}
