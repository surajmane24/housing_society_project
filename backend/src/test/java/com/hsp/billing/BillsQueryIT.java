package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.Member;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** F-004 US-12 (AC-12.1, 12.2, 12.4, 14.4): the committee's list, details and runs. */
class BillsQueryIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    final JdbcTemplate jdbc = OwnerJdbc.template();

    @Test
    void listFiltersSummaryAndDetails() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        BillingApi api = new BillingApi(mvc);
        String wingA = api.wing(admin, "QA");
        String wingB = api.wing(admin, "QB");
        String f1 = api.flat(admin, wingA, "1");
        api.flat(admin, wingA, "2");
        api.flat(admin, wingB, "1");
        Member owner = BillsApiSupport.person(login, admin, "Asha Rao", Role.OWNER);
        BillsApiSupport.addOwner(api, admin, f1, owner);
        api.head(admin, "Maintenance", "PER_SQFT", "ALL_FLATS", 1, "2.75", null, null);
        api.head(admin, "Sinking fund", "FIXED_PER_FLAT", "ALL_FLATS", 2, "500.00", null, null);
        BillsApiSupport.settings(api, admin);
        String run = BillsApiSupport.generate(api, admin);
        api.get(admin, "/api/v1/bills").andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(3)).andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.liveTotal").value("8512.50")).andExpect(jsonPath("$.items[0].flatLabel").value("QA-1")).andExpect(jsonPath("$.items[0].total").value("2837.50"))
                .andExpect(jsonPath("$.items[0].billedTo[0]").value("Asha Rao")).andExpect(jsonPath("$.items[0].status").value("ISSUED"))
                .andExpect(jsonPath("$.items[0].billingMonth").value(BillsApiSupport.now().toString())).andExpect(jsonPath("$.items[0].billNumber").isNotEmpty());
        api.get(admin, "/api/v1/bills?wingId=" + wingB).andExpect(jsonPath("$.totalItems").value(1));
        api.get(admin, "/api/v1/bills?flatId=" + f1).andExpect(jsonPath("$.totalItems").value(1));
        api.get(admin, "/api/v1/bills?search=qb-1").andExpect(jsonPath("$.totalItems").value(1));
        api.get(admin, "/api/v1/bills?search=000002").andExpect(jsonPath("$.totalItems").value(1));
        api.get(admin, "/api/v1/bills?search=%25").andExpect(jsonPath("$.totalItems").value(0));
        api.get(admin, "/api/v1/bills?month=" + BillsApiSupport.now().minusMonths(1)).andExpect(jsonPath("$.totalItems").value(0)).andExpect(jsonPath("$.liveTotal").value("0.00"));
        api.get(admin, "/api/v1/bills?sort=total,asc&size=2").andExpect(jsonPath("$.items.length()").value(2)).andExpect(jsonPath("$.totalItems").value(3));
        // details, the note is the one of the bill date even after the settings changed
        String id = FlatIds.first(api, admin, "QA-1");
        api.put(admin, "/api/v1/billing-settings", "{\"autoBilling\":false,\"firstBillingMonth\":\"" + BillsApiSupport.now() + "\",\"billDay\":1,\"dueDays\":15,\"billNote\":\"Changed\",\"version\":0}")
                .andExpect(status().isOk());
        api.get(admin, "/api/v1/bills/" + id).andExpect(status().isOk()).andExpect(jsonPath("$.note").value("Pay by UPI\nThank you")).andExpect(jsonPath("$.lines.length()").value(2))
                .andExpect(jsonPath("$.lines[0].headName").value("Maintenance")).andExpect(jsonPath("$.lines[0].quantity").value("850.00")).andExpect(jsonPath("$.lines[0].rate").value("2.75"))
                .andExpect(jsonPath("$.lines[0].amount").value("2337.50")).andExpect(jsonPath("$.area").value("850.00")).andExpect(jsonPath("$.areaBasis").isNotEmpty())
                .andExpect(jsonPath("$.society.name").isNotEmpty()).andExpect(jsonPath("$.total").value("2837.50")).andExpect(jsonPath("$.status").value("ISSUED"))
                .andExpect(jsonPath("$.cancelReason").value((Object) null));
        // cancelled: facts, and not in the live total
        api.post(admin, "/api/v1/bills/" + id + "/cancel", "{\"reason\":\"Wrong owner name\",\"version\":0}").andExpect(status().isOk());
        api.get(admin, "/api/v1/bills/" + id).andExpect(jsonPath("$.cancelledByName").isNotEmpty()).andExpect(jsonPath("$.cancelledAt").isNotEmpty());
        api.get(admin, "/api/v1/bills").andExpect(jsonPath("$.totalItems").value(3)).andExpect(jsonPath("$.liveTotal").value("5675.00"));
        api.get(admin, "/api/v1/bills?status=CANCELLED").andExpect(jsonPath("$.totalItems").value(1));
        // runs
        api.get(admin, "/api/v1/bill-runs").andExpect(jsonPath("$.items[0].id").value(run)).andExpect(jsonPath("$.items[0].startedByName").isNotEmpty())
                .andExpect(jsonPath("$.items[0].total").value("8512.50"));
        // the list fields are also a contract for a bill of another society
        LoggedIn other = login.active(Set.of(Role.SOCIETY_ADMIN));
        api.get(other, "/api/v1/bills/" + id).andExpect(status().isNotFound());
        api.get(other, "/api/v1/bills").andExpect(jsonPath("$.totalItems").value(0));
    }

    @Test
    void moneyIsAString() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        BillingApi api = new BillingApi(mvc);
        api.flat(admin, api.wing(admin, "QM"), "1");
        api.head(admin, "Fixed", "FIXED_PER_FLAT", "ALL_FLATS", 1, "500", null, null);
        BillsApiSupport.settings(api, admin);
        BillsApiSupport.generate(api, admin);
        String body = api.get(admin, "/api/v1/bills").andReturn().getResponse().getContentAsString();
        assertThat(body).contains("\"total\":\"500.00\"").contains("\"liveTotal\":\"500.00\"");
        String details = api.get(admin, "/api/v1/bills/" + FlatIds.first(api, admin, "QM-1")).andReturn().getResponse().getContentAsString();
        assertThat(details).contains("\"rate\":\"500.00\"").contains("\"quantity\":\"1.00\"").contains("\"amount\":\"500.00\"");
        assertThat(api.get(admin, "/api/v1/bill-runs").andReturn().getResponse().getContentAsString()).contains("\"total\":\"500.00\"");
    }

    /** Looks a bill id up through the list (the API has no "bill of flat" shortcut). */
    static final class FlatIds {
        static String first(BillingApi api, LoggedIn admin, String label) throws Exception {
            List<String> ids = BillingApi.readAny(api.get(admin, "/api/v1/bills?search=" + label), "$.items[*].id");
            return ids.get(0);
        }
    }
}
