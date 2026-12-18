package com.hsp.billing;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Set;

/** Shared set-up of the bill tests: a society with flats, heads, settings, and the owner / tenant helpers. */
final class BillsApiSupport {

    private BillsApiSupport() {}

    static YearMonth now() {
        return YearMonth.now(ZoneId.of("Asia/Kolkata"));
    }

    static void settings(BillingApi api, LoggedIn admin) throws Exception {
        api.put(admin, "/api/v1/billing-settings", "{\"autoBilling\":false,\"firstBillingMonth\":\"" + now() + "\",\"billDay\":1,\"dueDays\":15,\"billNote\":\"Pay by UPI\\nThank you\",\"version\":null}")
                .andExpect(status().isOk());
    }

    static Member person(TestLogin login, LoggedIn admin, String name, Role role) {
        return login.member(admin.society(), TestLogin.randomMobile(), name, Set.of(role), MemberStatus.ACTIVE);
    }

    static void addOwner(BillingApi api, LoggedIn admin, String flat, Member m) throws Exception {
        api.post(admin, "/api/v1/flats/" + flat + "/owners", "{\"person\":" + BillingApi.existing(m.getId()) + ",\"ownerSince\":\"2018-01-01\",\"flatVersion\":"
                + api.flatVersion(admin, flat) + "}").andExpect(status().isCreated());
    }

    static void addTenant(BillingApi api, LoggedIn admin, String flat, Member m, String movedIn) throws Exception {
        api.post(admin, "/api/v1/flats/" + flat + "/tenancy", "{\"tenants\":[" + BillingApi.existing(m.getId()) + "],\"primaryIndex\":0,\"movedInOn\":\"" + movedIn
                + "\",\"flatVersion\":" + api.flatVersion(admin, flat) + "}").andExpect(status().isCreated());
    }

    static String generate(BillingApi api, LoggedIn admin) throws Exception {
        return BillingApi.read(api.post(admin, "/api/v1/bill-runs", "{\"month\":\"" + now() + "\"}").andExpect(status().isCreated()), "$.id");
    }
}
