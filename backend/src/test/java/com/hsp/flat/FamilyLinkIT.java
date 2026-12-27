package com.hsp.flat;

import com.hsp.common.testsupport.OwnerJdbc;
import static org.assertj.core.api.Assertions.assertThat;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * F-003 US-7 (family): the admin adds to either household, a resident only to his own (AC-7.1 to 7.8), decision D-1 (neutral answer for a
 * number already in HSP), the limit of BR-12 (set to 2 here), and that the household ends with its last owner. Each test makes its own society.
 */
@TestPropertySource(properties = "hsp.flat.max-family-per-household=2")
class FamilyLinkIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    JdbcTemplate jdbc = OwnerJdbc.template();

    private FlatApi api() {
        return new FlatApi(mvc);
    }

    private String ownerOf(FlatApi api, LoggedIn admin, String flatId, Member m) throws Exception {
        return FlatApi.read(api.post(admin, "/api/v1/flats/" + flatId + "/owners", "{\"person\":" + FlatApi.existing(m.getId()) + ",\"ownerSince\":\"2019-01-01\",\"flatVersion\":"
                + api.flatVersion(admin, flatId) + "}").andExpect(status().isCreated()), "$.link.linkId");
    }

    private static String family(String name, String mobile) {
        return "{\"name\":\"" + name + "\"," + TestPeople.emailField(mobile) + "\"mobile\":\"" + mobile + "\",\"familyRelation\":\"SPOUSE\"}";
    }

    private String rolesOf(String mobile) {
        return jdbc.queryForObject("select array_to_string(m.roles, ',') from society_member m join person p on p.id = m.person_id where p.mobile = ?", String.class, mobile);
    }

    @Test
    void anOwnerAddsFamilyToHisOwnHouseholdAndTheyAreNotAdminsOrOwners() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flatId = api.flat(admin, api.wing(admin, "A"), "1");
        Member owner = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        ownerOf(api, admin, flatId, owner);
        LoggedIn ownerIn = login.login(owner, "WEB");
        String mobile = TestLogin.randomMobile().e164();
        api.post(ownerIn, "/api/v1/my-flats/" + flatId + "/family", family("Sita Rao", mobile)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.invited").value(true)).andExpect(jsonPath("$.flat.household.length()").value(2)).andExpect(jsonPath("$.flat.head").value(true))
                .andExpect(jsonPath("$.flat.household[1].relation").value("FAMILY")).andExpect(jsonPath("$.flat.household[1].addedByName").isNotEmpty())
                .andExpect(jsonPath("$.flat.household[0].mobile").isNotEmpty());
        assertThat(rolesOf(mobile)).isEqualTo("FAMILY_MEMBER");
        assertThat(jdbc.queryForObject("select status from society_member m join person p on p.id = m.person_id where p.mobile = ?", String.class, mobile)).isEqualTo("INVITED");
        // the admin sees the family member in the owner household, as added by the owner
        api.get(admin, "/api/v1/flats/" + flatId).andExpect(jsonPath("$.ownerHousehold.members.length()").value(2));
    }

    @Test
    void aNumberAlreadyInHspGetsTheNeutralAnswerForAResidentAndTheSamePersonIsAlreadyLinked() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flatId = api.flat(admin, api.wing(admin, "B"), "1");
        Member owner = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        ownerOf(api, admin, flatId, owner);
        LoggedIn ownerIn = login.login(owner, "WEB");
        // D-1: a person of the same society and a person of another society get the same answer
        Member neighbour = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        Member stranger = login.member(login.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        String sameSociety = api.post(ownerIn, "/api/v1/my-flats/" + flatId + "/family", family("Sita Rao", neighbour.getPerson().getMobile().e164()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MOBILE_NOT_AVAILABLE")).andReturn().getResponse().getContentAsString();
        String otherSociety = api.post(ownerIn, "/api/v1/my-flats/" + flatId + "/family", family("Sita Rao", stranger.getPerson().getMobile().e164()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MOBILE_NOT_AVAILABLE")).andReturn().getResponse().getContentAsString();
        assertThat(sameSociety).doesNotContain("existingPersonId").doesNotContain(neighbour.getId().toString());
        assertThat(otherSociety).doesNotContain("existingPersonId");
        // AC-7.6: somebody already in this flat
        String mobile = TestLogin.randomMobile().e164();
        api.post(ownerIn, "/api/v1/my-flats/" + flatId + "/family", family("Sita Rao", mobile)).andExpect(status().isCreated());
        api.post(ownerIn, "/api/v1/my-flats/" + flatId + "/family", family("Sita Rao", mobile)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_LINKED"));
        api.post(ownerIn, "/api/v1/my-flats/" + flatId + "/family", family("Own Owner", owner.getPerson().getMobile().e164())).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_LINKED"));
        // the admin, in contrast, is told whose number it is and links the existing person
        api.post(admin, "/api/v1/flats/" + flatId + "/family", "{\"household\":\"OWNER\",\"person\":" + FlatApi.existing(neighbour.getId()) + ",\"familyRelation\":\"BROTHER\"}")
                .andExpect(status().isCreated());
    }

    @Test
    void theLimitOfTheHouseholdIsEnforcedWithTheLimitInTheAnswer() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flatId = api.flat(admin, api.wing(admin, "C"), "1");
        Member owner = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        ownerOf(api, admin, flatId, owner);
        LoggedIn ownerIn = login.login(owner, "WEB");
        for (int i = 0; i < 2; i++) {
            api.post(ownerIn, "/api/v1/my-flats/" + flatId + "/family", family("Family Person", TestLogin.randomMobile().e164())).andExpect(status().isCreated());
        }
        api.post(ownerIn, "/api/v1/my-flats/" + flatId + "/family", family("Family Person", TestLogin.randomMobile().e164())).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FAMILY_LIMIT")).andExpect(jsonPath("$.limit").value(2));
        api.post(admin, "/api/v1/flats/" + flatId + "/family", "{\"household\":\"OWNER\",\"person\":" + FlatApi.newPerson("Family Person", TestLogin.randomMobile().e164()) + ",\"familyRelation\":\"SON\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("FAMILY_LIMIT"));
    }

    @Test
    void aFamilyMemberOfTheFlatCannotAddAndAnOwnerCannotReachTheTenantHouseholdOrAnotherFlat() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flatId = api.flat(admin, api.wing(admin, "D"), "1");
        String otherFlat = api.flat(admin, api.wing(admin, "E"), "1");
        Member owner = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        ownerOf(api, admin, flatId, owner);
        LoggedIn ownerIn = login.login(owner, "WEB");
        // a tenant household with a tenant who has a family member
        Member tenant = login.member(admin.society(), Set.of(Role.TENANT), MemberStatus.ACTIVE);
        api.post(admin, "/api/v1/flats/" + flatId + "/tenancy", "{\"tenants\":[" + FlatApi.existing(tenant.getId()) + "],\"movedInOn\":\"2024-02-01\",\"flatVersion\":" + api.flatVersion(admin, flatId) + "}").andExpect(status().isCreated());
        LoggedIn tenantIn = login.login(tenant, "WEB");
        String tenantFamilyMobile = TestLogin.randomMobile().e164();
        String tenantFamilyLink = FlatApi.read(api.post(tenantIn, "/api/v1/my-flats/" + flatId + "/family", family("Tenant Spouse", tenantFamilyMobile)).andExpect(status().isCreated()), "$.flat.household[1].linkId");
        // AC-7.4: the owner sees only his own household, and cannot end a family member of the tenants
        api.get(ownerIn, "/api/v1/my-flats/" + flatId).andExpect(jsonPath("$.household.length()").value(1)).andExpect(jsonPath("$.primaryTenantName").isNotEmpty());
        api.post(ownerIn, "/api/v1/my-flats/" + flatId + "/family/" + tenantFamilyLink + "/end", "{\"date\":\"2024-05-01\",\"version\":0}").andExpect(status().isNotFound());
        // a flat where he has no link is not found (AC-9.4), also to write
        api.post(ownerIn, "/api/v1/my-flats/" + otherFlat + "/family", family("Nobody Here", TestLogin.randomMobile().e164())).andExpect(status().isNotFound());
        // AC-7.3: a family member of the flat may not add
        api.get(tenantIn, "/api/v1/my-flats/" + flatId).andExpect(jsonPath("$.household.length()").value(2));
        Member familyMember = login.member(admin.society(), Set.of(Role.FAMILY_MEMBER), MemberStatus.ACTIVE);
        api.post(admin, "/api/v1/flats/" + flatId + "/family", "{\"household\":\"OWNER\",\"person\":" + FlatApi.existing(familyMember.getId()) + ",\"familyRelation\":\"SON\"}").andExpect(status().isCreated());
        LoggedIn familyIn = login.login(familyMember, "WEB");
        api.get(familyIn, "/api/v1/my-flats/" + flatId).andExpect(jsonPath("$.head").value(false)).andExpect(jsonPath("$.household[0].mobile").doesNotExist());
        api.post(familyIn, "/api/v1/my-flats/" + flatId + "/family", family("Another One", TestLogin.randomMobile().e164())).andExpect(status().isForbidden());
    }

    @Test
    void theOwnerEndsAFamilyMemberAndTheLastOwnerLeavingTakesTheFamilyAlong() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flatId = api.flat(admin, api.wing(admin, "F"), "1");
        Member owner = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        String ownerLink = ownerOf(api, admin, flatId, owner);
        LoggedIn ownerIn = login.login(owner, "WEB");
        String m1 = TestLogin.randomMobile().e164();
        String m2 = TestLogin.randomMobile().e164();
        String link1 = FlatApi.read(api.post(ownerIn, "/api/v1/my-flats/" + flatId + "/family", family("First Member", m1)).andExpect(status().isCreated()), "$.flat.household[1].linkId");
        api.post(ownerIn, "/api/v1/my-flats/" + flatId + "/family", family("Second Member", m2)).andExpect(status().isCreated());
        java.util.List<Integer> versions = FlatApi.readAny(api.get(ownerIn, "/api/v1/my-flats/" + flatId), "$.household[?(@.linkId=='" + link1 + "')].version");
        Integer v1 = versions.get(0);
        // the family members were added with the move-in date of the clock of the server: they leave on that same date
        java.util.List<String> movedIn = FlatApi.readAny(api.get(ownerIn, "/api/v1/my-flats/" + flatId), "$.household[?(@.linkId=='" + link1 + "')].movedInOn");
        String leavesOn = movedIn.get(0);
        // he cannot end his own link through the family endpoint
        api.post(ownerIn, "/api/v1/my-flats/" + flatId + "/family/" + ownerLink + "/end", "{\"date\":\"2024-05-01\",\"version\":0}").andExpect(status().isNotFound());
        api.post(ownerIn, "/api/v1/my-flats/" + flatId + "/family/" + link1 + "/end", "{\"date\":\"" + leavesOn + "\",\"version\":" + v1 + "}").andExpect(status().isOk())
                .andExpect(jsonPath("$.household.length()").value(2));
        assertThat(jdbc.queryForObject("select status from society_member m join person p on p.id = m.person_id where p.mobile = ?", String.class, m1)).isEqualTo("DEACTIVATED");
        // the admin ends the owner: the remaining family goes with him
        Integer ov = FlatApi.readAny(api.get(admin, "/api/v1/flats/" + flatId), "$.ownerHousehold.members[0].version");
        api.post(admin, "/api/v1/flats/" + flatId + "/links/" + ownerLink + "/end", "{\"date\":\"" + leavesOn + "\",\"version\":" + ov + "}").andExpect(status().isOk())
                .andExpect(jsonPath("$.ownerHousehold.members.length()").value(0));
        assertThat(jdbc.queryForObject("select status from society_member m join person p on p.id = m.person_id where p.mobile = ?", String.class, m2)).isEqualTo("DEACTIVATED");
        // the flat has no owner household now: a family member cannot be added to it
        api.post(admin, "/api/v1/flats/" + flatId + "/family", "{\"household\":\"OWNER\",\"person\":" + FlatApi.newPerson("Late Member", TestLogin.randomMobile().e164()) + ",\"familyRelation\":\"SON\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_STATE"));
        api.post(admin, "/api/v1/flats/" + flatId + "/family", "{\"household\":\"TENANT\",\"person\":" + FlatApi.newPerson("Late Member", TestLogin.randomMobile().e164()) + ",\"familyRelation\":\"SON\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_STATE"));
    }
}
