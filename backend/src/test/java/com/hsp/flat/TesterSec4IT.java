package com.hsp.flat;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

/** Tester round 3, T-C0 (a): the other direction of SEC-4 (an owner probing the tenant household) and the honest answer for the own household. */
class TesterSec4IT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;

    private Member person(LoggedIn admin, String name, Set<Role> roles) {
        return login.member(admin.society(), TestLogin.randomMobile(), name, roles, MemberStatus.ACTIVE);
    }

    private String fam(String mobile) {
        return "{\"name\":\"Probe Name\"," + TestPeople.emailField(mobile) + "\"mobile\":\"" + mobile + "\",\"familyRelation\":\"SPOUSE\"}";
    }

    @Test
    void anOwnerCannotLearnWhoLivesInTheTenantHouseholdAndAnAddedFamilyMemberIsAlreadyLinkedOnlyInTheOwnHousehold() throws Exception {
        FlatApi api = new FlatApi(mvc);
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flat = api.flat(admin, api.wing(admin, "T4"), "1");
        Member owner = person(admin, "Olga Owner", Set.of(Role.OWNER));
        Member tenant = person(admin, "Tim Tenant", Set.of(Role.TENANT));
        Member tenantFam = person(admin, "Tina Tenant", Set.of(Role.FAMILY_MEMBER));
        Member ownerFam = person(admin, "Oscar Relative", Set.of(Role.FAMILY_MEMBER));
        api.post(admin, "/api/v1/flats/" + flat + "/owners", "{\"person\":" + FlatApi.existing(owner.getId()) + ",\"ownerSince\":\"2018-01-01\",\"flatVersion\":" + api.flatVersion(admin, flat) + "}").andExpect(status().isCreated());
        api.post(admin, "/api/v1/flats/" + flat + "/tenancy", "{\"tenants\":[" + FlatApi.existing(tenant.getId()) + "],\"primaryIndex\":0,\"movedInOn\":\"2023-01-01\",\"flatVersion\":" + api.flatVersion(admin, flat) + "}").andExpect(status().isCreated());
        api.post(admin, "/api/v1/flats/" + flat + "/family", "{\"household\":\"TENANT\",\"person\":" + FlatApi.existing(tenantFam.getId()) + ",\"familyRelation\":\"SPOUSE\",\"movedInOn\":\"2023-06-01\"}").andExpect(status().isCreated());
        api.post(admin, "/api/v1/flats/" + flat + "/family", "{\"household\":\"OWNER\",\"person\":" + FlatApi.existing(ownerFam.getId()) + ",\"familyRelation\":\"SPOUSE\",\"movedInOn\":\"2023-06-01\"}").andExpect(status().isCreated());
        LoggedIn ownerIn = login.login(owner, "WEB");
        api.post(ownerIn, "/api/v1/my-flats/" + flat + "/family", fam(tenantFam.getPerson().getMobile().e164())).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MOBILE_NOT_AVAILABLE"));
        api.post(ownerIn, "/api/v1/my-flats/" + flat + "/family", fam(tenant.getPerson().getMobile().e164())).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MOBILE_NOT_AVAILABLE"));
        // the own household: the real reason is allowed
        api.post(ownerIn, "/api/v1/my-flats/" + flat + "/family", fam(ownerFam.getPerson().getMobile().e164())).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_LINKED"));
        LoggedIn tenantIn = login.login(tenant, "WEB");
        api.post(tenantIn, "/api/v1/my-flats/" + flat + "/family", fam(tenantFam.getPerson().getMobile().e164())).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_LINKED"));
        api.post(tenantIn, "/api/v1/my-flats/" + flat + "/family", fam(owner.getPerson().getMobile().e164())).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MOBILE_NOT_AVAILABLE"));
    }
}
