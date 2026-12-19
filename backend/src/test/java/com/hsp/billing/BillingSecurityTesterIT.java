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
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * F-004 security tester additions: cross-society and cross-flat access, mass assignment, money and input validation, and
 * the answers to hostile query parameters. Everything goes through the real API; the database owner only reads and checks.
 */
class BillingSecurityTesterIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    final JdbcTemplate owner = OwnerJdbc.template();

    record S(LoggedIn admin, BillingApi api, String wing, String flat, String head, String billId) {}

    S society(String code) throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        BillingApi api = new BillingApi(mvc);
        String wing = api.wing(admin, code);
        String flat = api.flat(admin, wing, "1");
        String head = api.head(admin, "Maintenance", "PER_SQFT", "ALL_FLATS", 1, "2.75", null, null);
        BillsApiSupport.settings(api, admin);
        BillsApiSupport.generate(api, admin);
        List<String> ids = BillingApi.readAny(api.get(admin, "/api/v1/bills"), "$.items[*].id");
        return new S(admin, api, wing, flat, head, ids.get(0));
    }

    // SEC-T1: every billing endpoint with the id of ANOTHER society's object answers 404 (never 200, 403 would also confirm existence)
    @Test
    void everyBillingEndpointAnswers404ForAnotherSocietysIds() throws Exception {
        S b = society("XB");
        LoggedIn a = login.active(Set.of(Role.SOCIETY_ADMIN, Role.TREASURER));
        BillingApi api = b.api();
        String rate = BillingApi.<List<String>>readAny(api.get(b.admin(), "/api/v1/charge-heads/" + b.head()), "$.rates[*].id").get(0);
        api.put(a, "/api/v1/charge-heads/" + b.head(), BillingApi.updateBody("Hijack", "PER_SQFT", "ALL_FLATS", 1, BillingApi.rate("9.99", null, null), 0)).andExpect(status().isNotFound());
        api.post(a, "/api/v1/charge-heads/" + b.head() + "/activate", "{\"version\":0}").andExpect(status().isNotFound());
        api.post(a, "/api/v1/charge-heads/" + b.head() + "/deactivate", "{\"version\":0}").andExpect(status().isNotFound());
        api.delete(a, "/api/v1/charge-heads/" + b.head() + "?version=0").andExpect(status().isNotFound());
        api.post(a, "/api/v1/charge-heads/" + b.head() + "/rates", "{\"effectiveFrom\":\"" + BillsApiSupport.now().plusMonths(1) + "\",\"residentialRate\":\"1.00\",\"version\":0}")
                .andExpect(status().isNotFound());
        api.delete(a, "/api/v1/charge-heads/" + b.head() + "/rates/" + rate + "?version=0").andExpect(status().isNotFound());
        api.put(a, "/api/v1/charge-heads/" + b.head() + "/flats", "{\"version\":0,\"flats\":[]}").andExpect(status().isNotFound());
        api.get(a, "/api/v1/bills/" + b.billId()).andExpect(status().isNotFound());
        api.post(a, "/api/v1/bills/" + b.billId() + "/cancel", "{\"reason\":\"Not my bill\",\"version\":0}").andExpect(status().isNotFound());
        // the bill of B is untouched
        assertThat(owner.queryForObject("select status from bill where id = ?::uuid", String.class, b.billId())).isEqualTo("ISSUED");
        assertThat(owner.queryForObject("select name from charge_head where id = ?::uuid", String.class, b.head())).isEqualTo("Maintenance");
    }

    // SEC-T2: a selected-flats head of society A cannot select a flat of society B (and the answer does not say it exists in B)
    @Test
    void aFlatOfAnotherSocietyCannotBeSelected() throws Exception {
        S b = society("XC");
        LoggedIn a = login.active(Set.of(Role.SOCIETY_ADMIN));
        BillingApi api = b.api();
        String head = api.head(a, "Lift", "PER_UNIT", "SELECTED_FLATS", 2, null, null, "10.00");
        long v = api.headVersion(a, head);
        api.put(a, "/api/v1/charge-heads/" + head + "/flats", "{\"version\":" + v + ",\"flats\":[{\"flatId\":\"" + b.flat() + "\",\"units\":2}]}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("flats[0].flatId"));
        assertThat(owner.queryForObject("select count(*) from charge_head_flat where flat_id = ?::uuid", Integer.class, b.flat())).isZero();
    }

    // SEC-T3: a resident (owner of a flat) reads only his flat; cannot reach committee endpoints; the id of a bill of the next flat is 404
    @Test
    void ownerOfOneFlatCannotReadOrCancelTheBillOfAnother() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        BillingApi api = new BillingApi(mvc);
        String wing = api.wing(admin, "XD");
        String f1 = api.flat(admin, wing, "1");
        api.flat(admin, wing, "2");
        api.head(admin, "Maintenance", "PER_SQFT", "ALL_FLATS", 1, "2.75", null, null);
        BillsApiSupport.settings(api, admin);
        Member m = BillsApiSupport.person(login, admin, "Asha Rao", Role.OWNER);
        BillsApiSupport.addOwner(api, admin, f1, m);
        BillsApiSupport.generate(api, admin);
        List<String> ids = BillingApi.readAny(api.get(admin, "/api/v1/bills?search=XD-2"), "$.items[*].id");
        String other = ids.get(0);
        LoggedIn me = login.login(m, "WEB");
        api.get(me, "/api/v1/my-bills/" + other).andExpect(status().isNotFound());
        api.get(me, "/api/v1/bills/" + other).andExpect(status().isForbidden());
        api.post(me, "/api/v1/bills/" + other + "/cancel", "{\"reason\":\"Not mine\",\"version\":0}").andExpect(status().isForbidden());
        api.post(me, "/api/v1/bill-runs", "{\"month\":\"" + BillsApiSupport.now() + "\"}").andExpect(status().isForbidden());
        api.get(me, "/api/v1/billing-settings").andExpect(status().isForbidden());
        api.get(me, "/api/v1/charge-heads").andExpect(status().isForbidden());
        // a flatId filter of the flat next door gives an empty page, not a list
        String f2 = owner.queryForObject("select id::text from flat where wing_id = ?::uuid and number = '2' and society_id = ?", String.class, wing, admin.society().getId());
        api.get(me, "/api/v1/my-bills?flatId=" + f2).andExpect(jsonPath("$.totalItems").value(0)).andExpect(jsonPath("$.items.length()").value(0));
        // no personal data of other residents on the bill list of the owner
        String body = api.get(me, "/api/v1/my-bills").andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("XD-2");
    }

    // SEC-T4: no token = 401 on all 23 billing endpoints
    @Test
    void withoutATokenEveryBillingEndpointIs401() throws Exception {
        String id = "00000000-0000-4000-8000-000000000001";
        String[][] calls = {
            {"GET", "/api/v1/billing-settings"}, {"PUT", "/api/v1/billing-settings"}, {"GET", "/api/v1/charge-heads"}, {"POST", "/api/v1/charge-heads"},
            {"GET", "/api/v1/charge-heads/" + id}, {"PUT", "/api/v1/charge-heads/" + id}, {"POST", "/api/v1/charge-heads/" + id + "/activate"},
            {"POST", "/api/v1/charge-heads/" + id + "/deactivate"}, {"DELETE", "/api/v1/charge-heads/" + id}, {"POST", "/api/v1/charge-heads/" + id + "/rates"},
            {"DELETE", "/api/v1/charge-heads/" + id + "/rates/" + id}, {"GET", "/api/v1/charge-heads/" + id + "/flats"}, {"PUT", "/api/v1/charge-heads/" + id + "/flats"},
            {"GET", "/api/v1/bill-runs/preview?month=2026-01"}, {"POST", "/api/v1/bill-runs"}, {"GET", "/api/v1/bill-runs"}, {"GET", "/api/v1/bill-runs/" + id},
            {"GET", "/api/v1/bills"}, {"GET", "/api/v1/bills/" + id}, {"POST", "/api/v1/bills/" + id + "/cancel"}, {"POST", "/api/v1/bills/cancel-month"},
            {"GET", "/api/v1/my-bills"}, {"GET", "/api/v1/my-bills/" + id}};
        for (String[] c : calls) {
            var req = MockMvcRequestBuilders.request(org.springframework.http.HttpMethod.valueOf(c[0]), c[1]).contentType("application/json").content("{}");
            mvc.perform(req).andExpect(status().isUnauthorized());
        }
    }

    // SEC-T5: mass assignment. Fields the caller must not set are ignored or refused, the stored row follows the server's rules
    @Test
    void extraFieldsInTheBodyChangeNothing() throws Exception {
        S s = society("XE");
        BillingApi api = s.api();
        // cancel with status / total / societyId / cancelledBy in the body: only reason and version count
        api.post(s.admin(), "/api/v1/bills/" + s.billId() + "/cancel",
                "{\"reason\":\"Wrong owner name\",\"version\":0,\"status\":\"ISSUED\",\"total\":\"0.01\",\"societyId\":\"00000000-0000-4000-8000-000000000009\",\"cancelledByMemberId\":\"00000000-0000-4000-8000-000000000009\"}")
                .andReturn();
        var row = owner.queryForMap("select status, total, society_id::text sid, cancelled_by_member_id::text by from bill where id = ?::uuid", s.billId());
        assertThat(row.get("sid")).isEqualTo(s.admin().society().getId().toString());
        assertThat(row.get("total").toString()).isNotEqualTo("0.01");
        assertThat(row.get("by") == null || row.get("by").equals(s.admin().member().getId().toString())).isTrue();
        // head create with society id, active flag, version and id
        String body = "{\"name\":\"Water\",\"description\":null,\"method\":\"FIXED_PER_FLAT\",\"appliesTo\":\"ALL_FLATS\",\"displayOrder\":3,\"rate\":" + BillingApi.rate("100.00", null, null)
                + ",\"id\":\"00000000-0000-4000-8000-0000000000aa\",\"societyId\":\"00000000-0000-4000-8000-000000000009\",\"active\":false,\"version\":99,\"createdBy\":\"root\"}";
        var res = api.post(s.admin(), "/api/v1/charge-heads", body).andReturn().getResponse();
        if (res.getStatus() == 201) {
            String id = com.jayway.jsonpath.JsonPath.read(res.getContentAsString(), "$.id");
            assertThat(id).isNotEqualTo("00000000-0000-4000-8000-0000000000aa");
            var h = owner.queryForMap("select society_id::text sid, active, created_by from charge_head where id = ?::uuid", id);
            assertThat(h.get("sid")).isEqualTo(s.admin().society().getId().toString());
            assertThat(h.get("created_by")).isNotEqualTo("root");
        } else {
            assertThat(res.getStatus()).isEqualTo(400);
        }
        assertThat(owner.queryForObject("select count(*) from charge_head where society_id = '00000000-0000-4000-8000-000000000009'", Integer.class)).isZero();
    }

    // SEC-T6: money. Every bad rate is a 400 with a field error, never a 500 and never a stored row
    @Test
    void badMoneyIsRefusedWithA400() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        BillingApi api = new BillingApi(mvc);
        String[] bad = {"\"-1.00\"", "\"0\"", "\"0.00\"", "\"0.001\"", "\"1.005\"", "\"1e4\"", "\"abc\"", "\"\"", "\"99999999.00\"", "\"1000.01\"", "-5", "1e400", "[]", "{}", "true", "\"NaN\"",
            "\"Infinity\"", "\"1,00\"", "\"१.००\""};
        int n = 0;
        for (String r : bad) {
            String body = "{\"name\":\"Bad" + n++ + "\",\"description\":null,\"method\":\"PER_SQFT\",\"appliesTo\":\"ALL_FLATS\",\"displayOrder\":1,\"rate\":{\"residentialRate\":" + r
                    + ",\"commercialRate\":null,\"unitRate\":null}}";
            int st = api.post(admin, "/api/v1/charge-heads", body).andReturn().getResponse().getStatus();
            assertThat(st).as("rate %s", r).isEqualTo(400);
        }
        assertThat(owner.queryForObject("select count(*) from charge_head where society_id = ?", Integer.class, admin.society().getId())).isZero();
        // the largest allowed rate is accepted, with 2 decimals kept
        api.post(admin, "/api/v1/charge-heads", BillingApi.headBody("Edge", "PER_SQFT", "ALL_FLATS", 1, "1000.00", null, null)).andExpect(status().isCreated());
    }

    // SEC-T7: other input. Hostile text, wrong shapes, paging and sort parameters
    @Test
    void hostileInputIsRefusedOrHarmless() throws Exception {
        S s = society("XF");
        BillingApi api = s.api();
        LoggedIn admin = s.admin();
        // names and reasons: markup, control characters, too long
        for (String name : new String[] {"Name\\u0000x", "Name\\nline", "=cmd|' /C calc'!A0", "  ", "x", "a".repeat(61)}) {
            int st = api.post(admin, "/api/v1/charge-heads", BillingApi.headBody(name, "FIXED_PER_FLAT", "ALL_FLATS", 5, "10.00", null, null)).andReturn().getResponse().getStatus();
            assertThat(st).as("name %s", name).isEqualTo(400);
        }
        api.post(admin, "/api/v1/bills/" + s.billId() + "/cancel", "{\"reason\":\"Bad\\u0000reason\",\"version\":0}").andExpect(status().isBadRequest());
        api.post(admin, "/api/v1/bills/" + s.billId() + "/cancel", "{\"reason\":\"" + "a".repeat(201) + "\",\"version\":0}").andExpect(status().isBadRequest());
        api.put(admin, "/api/v1/billing-settings", "{\"autoBilling\":false,\"firstBillingMonth\":null,\"billDay\":1,\"dueDays\":15,\"billNote\":\"Note\\u202Ereversed\",\"version\":0}").andExpect(status().isBadRequest());
        api.put(admin, "/api/v1/billing-settings", "{\"autoBilling\":false,\"firstBillingMonth\":null,\"billDay\":1,\"dueDays\":15,\"billNote\":\"" + "a".repeat(501) + "\",\"version\":0}").andExpect(status().isBadRequest());
        // query parameters
        api.get(admin, "/api/v1/bills?sort=total;drop table bill").andExpect(status().isBadRequest());
        api.get(admin, "/api/v1/bills?sort=societyId,asc").andExpect(status().isBadRequest());
        api.get(admin, "/api/v1/bills?sort=password").andExpect(status().isBadRequest());
        api.get(admin, "/api/v1/bills?month=2026-13").andExpect(status().isBadRequest());
        api.get(admin, "/api/v1/bills?month=' or 1=1 --").andExpect(status().isBadRequest());
        api.get(admin, "/api/v1/bills?flatId=notauuid").andExpect(status().isBadRequest());
        api.get(admin, "/api/v1/bills?status=PAID").andExpect(status().isBadRequest());
        api.get(admin, "/api/v1/bills?size=100000").andExpect(status().is4xxClientError());
        api.get(admin, "/api/v1/bills?page=-1").andExpect(status().isBadRequest());
        api.get(admin, "/api/v1/bills?search=" + "a".repeat(31)).andExpect(status().isBadRequest());
        api.get(admin, "/api/v1/bill-runs/preview?month=1900-01").andExpect(status().isBadRequest());
        // SQL wildcards and quotes in search are text, not patterns
        api.get(admin, "/api/v1/bills?search=%25").andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(0));
        api.get(admin, "/api/v1/bills?search=_").andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(0));
        api.get(admin, "/api/v1/bills?search=' OR '1'='1").andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(0));
        assertThat(owner.queryForObject("select count(*) from bill where society_id = ?", Integer.class, admin.society().getId())).isEqualTo(1);
        // cancel-month: the typed month must match, a different month is refused, nothing changes
        api.post(admin, "/api/v1/bills/cancel-month", "{\"month\":\"" + BillsApiSupport.now() + "\",\"confirmMonth\":\"2020-01\",\"reason\":\"Rates were wrong\"}").andExpect(status().isBadRequest());
        assertThat(owner.queryForObject("select status from bill where id = ?::uuid", String.class, s.billId())).isEqualTo("ISSUED");
    }

    // SEC-T8: audit rows of billing hold no phone number or e-mail, and the bill holds none either
    @Test
    void auditAndBillsHoldNoPhoneOrEmail() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        BillingApi api = new BillingApi(mvc);
        String wing = api.wing(admin, "XG");
        String f1 = api.flat(admin, wing, "1");
        api.head(admin, "Maintenance", "PER_SQFT", "ALL_FLATS", 1, "2.75", null, null);
        BillsApiSupport.settings(api, admin);
        Member m = BillsApiSupport.person(login, admin, "Asha Rao", Role.OWNER);
        BillsApiSupport.addOwner(api, admin, f1, m);
        BillsApiSupport.generate(api, admin);
        String mobile = m.getPerson().getMobile().e164();
        String digits = mobile.replaceAll("[^0-9]", "");
        Integer hits = owner.queryForObject("select count(*) from audit_log where society_id = ? and action like 'BILL%' and (detail::text like ? or detail::text like ? or detail::text like '%@%')",
                Integer.class, admin.society().getId(), "%" + digits.substring(digits.length() - 10) + "%", "%Asha%");
        assertThat(hits).isZero();
        String bill = owner.queryForObject("select row_to_json(b)::text || (select coalesce(string_agg(row_to_json(l)::text, ''), '') from bill_line l where l.bill_id = b.id) from bill b where society_id = ?",
                String.class, admin.society().getId());
        assertThat(bill).doesNotContain(digits.substring(digits.length() - 10)).doesNotContain("@");
    }
}
