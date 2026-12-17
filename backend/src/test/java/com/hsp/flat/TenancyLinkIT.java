package com.hsp.flat;

import com.hsp.common.testsupport.OwnerJdbc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** F-003 US-6 (tenancy): move-in, co-tenant, agreement and police verification, move-out, BR-4, BR-9, AC-6.5, access when the last link ends. */
class TenancyLinkIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    JdbcTemplate jdbc = OwnerJdbc.template();

    private String moveIn(String tenants, long flatVersion, String extra) {
        return "{\"tenants\":[" + tenants + "],\"movedInOn\":\"2024-02-01\",\"flatVersion\":" + flatVersion + extra + "}";
    }

    private String statusOf(Member m) {
        return jdbc.queryForObject("select status from society_member where id = ?", String.class, m.getId());
    }

    private String rolesOf(Member m) {
        return jdbc.queryForObject("select array_to_string(roles, ',') from society_member where id = ?", String.class, m.getId());
    }

    @Test
    void tenantsMoveInOneIsPrimaryTheFlatIsRentedAndAnExpiredAgreementIsShown() throws Exception {
        FlatApi api = new FlatApi(mvc);
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flatId = api.flat(admin, api.wing(admin, "A"), "1");
        Member oldTenant = login.member(admin.society(), Set.of(Role.TENANT), MemberStatus.ACTIVE);
        String tenants = FlatApi.existing(oldTenant.getId()) + "," + FlatApi.newPerson("Nisha Iyer", TestLogin.randomMobile().e164());
        api.post(admin, "/api/v1/flats/" + flatId + "/tenancy", moveIn(tenants, api.flatVersion(admin, flatId),
                ",\"agreementStart\":\"2024-02-01\",\"agreementEnd\":\"2024-12-31\",\"policeVerification\":\"DONE\",\"policeVerifiedOn\":\"2024-02-10\""))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.occupancy").value("RENTED")).andExpect(jsonPath("$.tenantHousehold.members.length()").value(2))
                .andExpect(jsonPath("$.tenantHousehold.members[0].primary").value(true)).andExpect(jsonPath("$.tenantHousehold.members[0].memberId").value(oldTenant.getId().toString()))
                .andExpect(jsonPath("$.tenantHousehold.agreementExpired").value(true)).andExpect(jsonPath("$.tenantHousehold.policeVerification").value("DONE"))
                .andExpect(jsonPath("$.tenantHousehold.movedInOn").value("2024-02-01"));
        assertThat(rolesOf(oldTenant)).isEqualTo("TENANT");
        // BR-4: a second tenancy is refused while the first is current
        api.post(admin, "/api/v1/flats/" + flatId + "/tenancy", moveIn(FlatApi.newPerson("Other Tenant", TestLogin.randomMobile().e164()), api.flatVersion(admin, flatId), ""))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TENANCY_EXISTS"));
        // the flat list shows it as rented
        api.get(admin, "/api/v1/flats/" + flatId).andExpect(jsonPath("$.hasHistory").value(true));
        assertThat(jdbc.queryForList("select action from audit_log where society_id = ? and target_type = 'tenancy'", String.class, admin.society().getId())).containsExactly("TENANCY_CHANGED");
    }

    @Test
    void theAgreementAndPoliceRulesGiveFieldErrors() throws Exception {
        FlatApi api = new FlatApi(mvc);
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flatId = api.flat(admin, api.wing(admin, "B"), "1");
        String person = FlatApi.newPerson("Nisha Iyer", TestLogin.randomMobile().e164());
        long v = api.flatVersion(admin, flatId);
        api.post(admin, "/api/v1/flats/" + flatId + "/tenancy", moveIn(person, v, ",\"agreementStart\":\"2024-02-01\",\"agreementEnd\":\"2024-02-01\""))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[?(@.field=='agreementEnd')]").isNotEmpty());
        api.post(admin, "/api/v1/flats/" + flatId + "/tenancy", moveIn(person, v, ",\"policeVerification\":\"PENDING\",\"policeVerifiedOn\":\"2024-02-10\""))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[?(@.field=='policeVerifiedOn')]").isNotEmpty());
        api.post(admin, "/api/v1/flats/" + flatId + "/tenancy", "{\"tenants\":[" + person + "],\"movedInOn\":\"2999-02-01\",\"flatVersion\":" + v + "}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[?(@.field=='movedInOn')]").isNotEmpty());
        api.post(admin, "/api/v1/flats/" + flatId + "/tenancy", "{\"tenants\":[],\"movedInOn\":\"2024-02-01\",\"flatVersion\":" + v + "}").andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("select count(*) from tenancy where society_id = ?", Long.class, admin.society().getId())).isZero();
    }

    @Test
    void aCoTenantJoinsTheAgreementIsChangedAndAStaleVersionIsRefused() throws Exception {
        FlatApi api = new FlatApi(mvc);
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flatId = api.flat(admin, api.wing(admin, "C"), "1");
        api.post(admin, "/api/v1/flats/" + flatId + "/tenancy", moveIn(FlatApi.newPerson("Nisha Iyer", TestLogin.randomMobile().e164()), api.flatVersion(admin, flatId), "")).andExpect(status().isCreated());
        String tenancyId = FlatApi.read(api.get(admin, "/api/v1/flats/" + flatId), "$.tenantHousehold.tenancyId");
        Integer tv = FlatApi.readAny(api.get(admin, "/api/v1/flats/" + flatId), "$.tenantHousehold.version");
        String co = "{\"person\":" + FlatApi.newPerson("Omar Khan", TestLogin.randomMobile().e164()) + ",\"movedInOn\":\"2024-03-01\",\"version\":" + tv + "}";
        api.post(admin, "/api/v1/flats/" + flatId + "/tenancy/" + tenancyId + "/tenants", co).andExpect(status().isCreated())
                .andExpect(jsonPath("$.link.primary").value(false)).andExpect(jsonPath("$.flat.tenantHousehold.members.length()").value(2));
        // the same version again: someone changed the tenancy meanwhile
        api.post(admin, "/api/v1/flats/" + flatId + "/tenancy/" + tenancyId + "/tenants", co).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
        Integer tv2 = FlatApi.readAny(api.get(admin, "/api/v1/flats/" + flatId), "$.tenantHousehold.version");
        api.put(admin, "/api/v1/flats/" + flatId + "/tenancy/" + tenancyId, "{\"agreementStart\":\"2024-02-01\",\"agreementEnd\":\"2999-01-31\",\"policeVerification\":\"PENDING\",\"version\":" + tv2 + "}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.tenantHousehold.agreementExpired").value(false)).andExpect(jsonPath("$.tenantHousehold.policeVerification").value("PENDING"));
    }

    @Test
    void aMoveOutEndsEveryTenantAndOnlyThoseWithNothingElseLoseAccess() throws Exception {
        FlatApi api = new FlatApi(mvc);
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String ownFlat = api.flat(admin, api.wing(admin, "D"), "1");
        String rented = api.flat(admin, api.wing(admin, "E"), "1");
        Member alsoOwner = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        api.post(admin, "/api/v1/flats/" + ownFlat + "/owners", "{\"person\":" + FlatApi.existing(alsoOwner.getId()) + ",\"ownerSince\":\"2019-01-01\",\"flatVersion\":" + api.flatVersion(admin, ownFlat) + "}").andExpect(status().isCreated());
        Member onlyTenant = login.member(admin.society(), Set.of(Role.TENANT), MemberStatus.ACTIVE);
        LoggedIn tenantIn = login.login(onlyTenant, "WEB");
        String tenants = FlatApi.existing(onlyTenant.getId()) + "," + FlatApi.existing(alsoOwner.getId());
        api.post(admin, "/api/v1/flats/" + rented + "/tenancy", moveIn(tenants, api.flatVersion(admin, rented), "")).andExpect(status().isCreated());
        assertThat(rolesOf(alsoOwner)).contains("OWNER").contains("TENANT");
        String tenancyId = FlatApi.read(api.get(admin, "/api/v1/flats/" + rented), "$.tenantHousehold.tenancyId");
        Integer tv = FlatApi.readAny(api.get(admin, "/api/v1/flats/" + rented), "$.tenantHousehold.version");
        api.post(admin, "/api/v1/flats/" + rented + "/end-preview", "{\"scope\":\"TENANT_HOUSEHOLD\"}").andExpect(jsonPath("$.losingAccess.length()").value(1))
                .andExpect(jsonPath("$.losingAccess[0].memberId").value(onlyTenant.getId().toString()));
        // a move-out before the move-in is refused
        api.post(admin, "/api/v1/flats/" + rented + "/tenancy/" + tenancyId + "/move-out", "{\"date\":\"2024-01-01\",\"version\":" + tv + "}").andExpect(status().isBadRequest());
        api.post(admin, "/api/v1/flats/" + rented + "/tenancy/" + tenancyId + "/move-out", "{\"date\":\"2024-08-31\",\"version\":" + tv + "}").andExpect(status().isOk())
                .andExpect(jsonPath("$.occupancy").value("VACANT")).andExpect(jsonPath("$.tenantHousehold").doesNotExist());
        assertThat(statusOf(onlyTenant)).isEqualTo("DEACTIVATED");
        api.get(tenantIn, "/api/v1/me").andExpect(status().isUnauthorized());
        assertThat(statusOf(alsoOwner)).isEqualTo("ACTIVE");
        assertThat(rolesOf(alsoOwner)).isEqualTo("OWNER");
        // the ended tenancy cannot be changed, and the flat can have a new one
        api.put(admin, "/api/v1/flats/" + rented + "/tenancy/" + tenancyId, "{\"policeVerification\":\"DONE\",\"version\":" + (tv + 1) + "}").andExpect(status().isConflict());
        api.post(admin, "/api/v1/flats/" + rented + "/tenancy", moveIn(FlatApi.newPerson("New Tenant", TestLogin.randomMobile().e164()), api.flatVersion(admin, rented), "")).andExpect(status().isCreated());
    }

    @Test
    void aTenancyOfAnotherFlatOrSocietyIsNotFoundAndOnlyTheAdminMayChangeIt() throws Exception {
        FlatApi api = new FlatApi(mvc);
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flatA = api.flat(admin, api.wing(admin, "F"), "1");
        String flatB = api.flat(admin, api.wing(admin, "G"), "1");
        api.post(admin, "/api/v1/flats/" + flatA + "/tenancy", moveIn(FlatApi.newPerson("Nisha Iyer", TestLogin.randomMobile().e164()), api.flatVersion(admin, flatA), "")).andExpect(status().isCreated());
        String tenancyId = FlatApi.read(api.get(admin, "/api/v1/flats/" + flatA), "$.tenantHousehold.tenancyId");
        // right tenancy, wrong flat in the path
        api.post(admin, "/api/v1/flats/" + flatB + "/tenancy/" + tenancyId + "/move-out", "{\"date\":\"2024-08-31\",\"version\":0}").andExpect(status().isNotFound());
        LoggedIn other = login.active(Set.of(Role.SOCIETY_ADMIN));
        api.post(other, "/api/v1/flats/" + flatA + "/tenancy/" + tenancyId + "/move-out", "{\"date\":\"2024-08-31\",\"version\":0}").andExpect(status().isNotFound());
        for (Role role : List.of(Role.TREASURER, Role.COMMITTEE_MEMBER, Role.OWNER, Role.TENANT, Role.FAMILY_MEMBER)) {
            LoggedIn who = login.active(admin.society(), Set.of(role));
            api.post(who, "/api/v1/flats/" + flatA + "/tenancy/" + tenancyId + "/move-out", "{\"date\":\"2024-08-31\",\"version\":0}").andExpect(status().isForbidden());
            api.put(who, "/api/v1/flats/" + flatA + "/tenancy/" + tenancyId, "{\"policeVerification\":\"DONE\",\"version\":0}").andExpect(status().isForbidden());
            api.post(who, "/api/v1/flats/" + flatA + "/tenancy", moveIn(FlatApi.newPerson("X Person", TestLogin.randomMobile().e164()), 0, "")).andExpect(status().isForbidden());
        }
    }
}
