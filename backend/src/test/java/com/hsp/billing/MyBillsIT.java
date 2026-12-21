package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.Member;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

/** F-004 US-13 (AC-13.1 to 13.4, 13.6, R-1): what an owner and a tenant see. */
class MyBillsIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;

    record World(LoggedIn admin, BillingApi api, String f1, String f2, String f3) {}

    World world(String wingCode) throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        BillingApi api = new BillingApi(mvc);
        String wing = api.wing(admin, wingCode);
        String f1 = api.flat(admin, wing, "1");
        String f2 = api.flat(admin, wing, "2");
        String f3 = api.flat(admin, wing, "3");
        api.head(admin, "Maintenance", "PER_SQFT", "ALL_FLATS", 1, "2.75", null, null);
        BillsApiSupport.settings(api, admin);
        return new World(admin, api, f1, f2, f3);
    }

    String billOf(World w, String label) throws Exception {
        List<String> ids = BillingApi.readAny(w.api().get(w.admin(), "/api/v1/bills?search=" + label), "$.items[*].id");
        return ids.get(0);
    }

    @Test
    void ownerSeesAllBillsOfHisFlatsAndDetailsEqualTheCommitteesView() throws Exception {
        World w = world("MA");
        Member owner = BillsApiSupport.person(login, w.admin(), "Asha Rao", Role.OWNER);
        BillsApiSupport.addOwner(w.api(), w.admin(), w.f1(), owner);
        BillsApiSupport.addOwner(w.api(), w.admin(), w.f2(), owner);
        BillsApiSupport.generate(w.api(), w.admin());
        LoggedIn me = login.login(owner, "WEB");
        w.api().get(me, "/api/v1/my-bills").andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(2)).andExpect(jsonPath("$.items[0].flatLabel").value("MA-1"))
                .andExpect(jsonPath("$.flats.length()").value(2)).andExpect(jsonPath("$.flats[0].relation").value("OWNER")).andExpect(jsonPath("$.items[0].total").value("2337.50"));
        w.api().get(me, "/api/v1/my-bills?flatId=" + w.f2()).andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].flatLabel").value("MA-2"));
        w.api().get(me, "/api/v1/my-bills?flatId=" + w.f3()).andExpect(jsonPath("$.totalItems").value(0));
        String id = billOf(w, "MA-1");
        String mine = w.api().get(me, "/api/v1/my-bills/" + id).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String committee = w.api().get(w.admin(), "/api/v1/bills/" + id).andReturn().getResponse().getContentAsString();
        // F-005 (design 9.4): the bill itself is the same; only the settlement block differs (the committee sees each payment, a resident a sum)
        assertThat(withoutSettlement(mine)).isEqualTo(withoutSettlement(committee));
        // a flat that is not mine, and the bills of the committee API are closed to me
        w.api().get(me, "/api/v1/my-bills/" + billOf(w, "MA-3")).andExpect(status().isNotFound());
        w.api().get(me, "/api/v1/bills").andExpect(status().isForbidden());
    }

    @Test
    void tenantSeesBillsFromMoveInOnly() throws Exception {
        World w = world("MB");
        Member owner = BillsApiSupport.person(login, w.admin(), "Asha Rao", Role.OWNER);
        Member tenant = BillsApiSupport.person(login, w.admin(), "Vikram Shah", Role.TENANT);
        BillsApiSupport.addOwner(w.api(), w.admin(), w.f1(), owner);
        BillsApiSupport.addTenant(w.api(), w.admin(), w.f1(), tenant, LocalDate.now(ZoneId.of("Asia/Kolkata")).toString());
        BillsApiSupport.generate(w.api(), w.admin());
        // the bill is dated one day before the move-in (set by the owner of the database, the API never changes a bill)
        new org.springframework.jdbc.core.JdbcTemplate(com.hsp.common.testsupport.OwnerJdbc.template().getDataSource()).update("update bill set bill_date = bill_date - 1, due_date = due_date - 1 where society_id = ?", w.admin().society().getId());
        LoggedIn t = login.login(tenant, "WEB");
        w.api().get(t, "/api/v1/my-bills").andExpect(jsonPath("$.totalItems").value(0)).andExpect(jsonPath("$.flats[0].relation").value("TENANT"));
        w.api().get(t, "/api/v1/my-bills/" + billOf(w, "MB-1")).andExpect(status().isNotFound());
        w.api().get(login.login(owner, "WEB"), "/api/v1/my-bills").andExpect(jsonPath("$.totalItems").value(1));
    }

    @Test
    void tenantFromMoveInOnSeesTheBill() throws Exception {
        World w = world("MC");
        Member owner = BillsApiSupport.person(login, w.admin(), "Asha Rao", Role.OWNER);
        Member tenant = BillsApiSupport.person(login, w.admin(), "Vikram Shah", Role.TENANT);
        BillsApiSupport.addOwner(w.api(), w.admin(), w.f1(), owner);
        BillsApiSupport.addTenant(w.api(), w.admin(), w.f1(), tenant, LocalDate.now(ZoneId.of("Asia/Kolkata")).withDayOfMonth(1).toString());
        BillsApiSupport.generate(w.api(), w.admin());
        LoggedIn t = login.login(tenant, "WEB");
        w.api().get(t, "/api/v1/my-bills").andExpect(jsonPath("$.totalItems").value(1));
        w.api().get(t, "/api/v1/my-bills/" + billOf(w, "MC-1")).andExpect(status().isOk());
        // a cancelled bill is shown as cancelled
        w.api().post(w.admin(), "/api/v1/bills/" + billOf(w, "MC-1") + "/cancel", "{\"reason\":\"Wrong owner name\",\"version\":0}").andExpect(status().isOk());
        w.api().get(t, "/api/v1/my-bills").andExpect(jsonPath("$.items[0].status").value("CANCELLED"));
    }

    @Test
    void familyOnlyAndUnlinkedPeople() throws Exception {
        World w = world("MD");
        BillsApiSupport.generate(w.api(), w.admin());
        Member family = BillsApiSupport.person(login, w.admin(), "Meera", Role.FAMILY_MEMBER);
        w.api().get(login.login(family, "WEB"), "/api/v1/my-bills").andExpect(status().isForbidden());
        Member unlinked = BillsApiSupport.person(login, w.admin(), "Nobody", Role.OWNER);
        w.api().get(login.login(unlinked, "WEB"), "/api/v1/my-bills").andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(0)).andExpect(jsonPath("$.flats.length()").value(0));
        w.api().get(login.login(unlinked, "WEB"), "/api/v1/my-bills/" + UUID.randomUUID()).andExpect(status().isNotFound());
    }

    @Test
    void anotherSocietysBillIsNotFound() throws Exception {
        World a = world("ME");
        Member owner = BillsApiSupport.person(login, a.admin(), "Asha Rao", Role.OWNER);
        BillsApiSupport.addOwner(a.api(), a.admin(), a.f1(), owner);
        BillsApiSupport.generate(a.api(), a.admin());
        World b = world("MF");
        Member ownerB = BillsApiSupport.person(login, b.admin(), "Bina", Role.OWNER);
        BillsApiSupport.addOwner(b.api(), b.admin(), b.f1(), ownerB);
        a.api().get(login.login(ownerB, "WEB"), "/api/v1/my-bills/" + billOf(a, "ME-1")).andExpect(status().isNotFound());
    }

    static tools.jackson.databind.JsonNode withoutSettlement(String json) throws Exception {
        tools.jackson.databind.node.ObjectNode n = (tools.jackson.databind.node.ObjectNode) new tools.jackson.databind.json.JsonMapper().readTree(json);
        n.remove("settlement");
        return n;
    }
}
