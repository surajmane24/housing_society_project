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
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * F-003 US-5 (owners): add, primary, end, transfer, end preview; BR-8 (roles follow the links), BR-11 (the last link ends access,
 * an admin who moves out keeps his access, E-9), AC-10.4 (people of F-002 keep their roles), the audit rows (AC-1.6). Each test makes
 * its own society, wing and flat.
 */
class OwnerLinkIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    JdbcTemplate jdbc = OwnerJdbc.template();

    private FlatApi api() {
        return new FlatApi(mvc);
    }

    private static String owner(String person, String since, Long flatVersion, Boolean primary) {
        return "{\"person\":" + person + ",\"ownerSince\":\"" + since + "\",\"flatVersion\":" + flatVersion + (primary == null ? "" : ",\"primary\":" + primary) + "}";
    }

    private String roles(Member m) {
        return jdbc.queryForObject("select array_to_string(roles, ',') from society_member where id = ?", String.class, m.getId());
    }

    private String statusOf(Member m) {
        return jdbc.queryForObject("select status from society_member where id = ?", String.class, m.getId());
    }

    @Test
    void aNewOwnerIsInvitedAndPrimaryAndTheRoleFollowsTheLink() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flatId = api.flat(admin, api.wing(admin, "A"), "302");
        long v = api.flatVersion(admin, flatId);
        String mobile = TestLogin.randomMobile().e164();

        api.post(admin, "/api/v1/flats/" + flatId + "/owners", owner(FlatApi.newPerson("Meera Rao", mobile), "2020-04-01", v, null))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.invited").value(true)).andExpect(jsonPath("$.link.primary").value(true))
                .andExpect(jsonPath("$.link.relation").value("OWNER")).andExpect(jsonPath("$.link.movedInOn").value("2020-04-01"))
                .andExpect(jsonPath("$.link.mobile").value(mobile)).andExpect(jsonPath("$.flat.occupancy").value("OWNER_OCCUPIED"))
                .andExpect(jsonPath("$.flat.hasHistory").value(true)).andExpect(jsonPath("$.flat.ownerHousehold.members.length()").value(1));
        Map<String, Object> row = jdbc.queryForMap("select m.status, array_to_string(m.roles, ',') roles, m.roles_follow_links from society_member m join person p on p.id = m.person_id where p.mobile = ?", mobile);
        assertThat(row).containsEntry("status", "INVITED").containsEntry("roles", "OWNER").containsEntry("roles_follow_links", true);
        // the flat version moved on: the form the admin had is outdated (BR-18)
        assertThat(api.flatVersion(admin, flatId)).isGreaterThan(v);
    }

    @Test
    void aSecondOwnerIsNotPrimaryAndAChosenPrimaryReplacesTheOldOne() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flatId = api.flat(admin, api.wing(admin, "A"), "1");
        String first = FlatApi.newPerson("Meera Rao", TestLogin.randomMobile().e164());
        String id1 = FlatApi.read(api.post(admin, "/api/v1/flats/" + flatId + "/owners", owner(first, "2020-04-01", api.flatVersion(admin, flatId), null)).andExpect(status().isCreated()), "$.link.linkId");
        String second = FlatApi.newPerson("Kiran Rao", TestLogin.randomMobile().e164());
        String id2 = FlatApi.read(api.post(admin, "/api/v1/flats/" + flatId + "/owners", owner(second, "2020-04-01", api.flatVersion(admin, flatId), null))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.link.primary").value(false)), "$.link.linkId");
        // the second becomes primary through the endpoint; the first is no longer primary
        List<Integer> linkVersions = FlatApi.readAny(api.get(admin, "/api/v1/flats/" + flatId), "$.ownerHousehold.members[?(@.linkId=='" + id2 + "')].version");
        Integer linkVersion = linkVersions.get(0);
        api.post(admin, "/api/v1/flats/" + flatId + "/links/" + id2 + "/primary", "{\"version\":" + linkVersion + "}").andExpect(status().isOk())
                .andExpect(jsonPath("$.ownerHousehold.members[0].linkId").value(id2)).andExpect(jsonPath("$.ownerHousehold.members[0].primary").value(true))
                .andExpect(jsonPath("$.ownerHousehold.members[1].primary").value(false));
        assertThat(jdbc.queryForObject("select count(*) from flat_link where flat_id = ? and is_primary and moved_out_on is null", Long.class, UUID.fromString(flatId))).isEqualTo(1);
        // AC-5.7: the primary cannot leave while another owner stays
        Integer v2 = FlatApi.readAny(api.get(admin, "/api/v1/flats/" + flatId), "$.ownerHousehold.members[0].version");
        api.post(admin, "/api/v1/flats/" + flatId + "/links/" + id2 + "/end", "{\"date\":\"2024-01-01\",\"version\":" + v2 + "}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PRIMARY_MUST_CHANGE"));
        assertThat(id1).isNotEqualTo(id2);
    }

    @Test
    void thePeopleOfF002KeepTheirRolesUntilTheFirstLinkAndThenFollowTheLinks() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        // an F-002 person: Owner and Tenant by hand, not linked
        Member old = login.member(admin.society(), Set.of(Role.OWNER, Role.TENANT), MemberStatus.ACTIVE);
        assertThat(roles(old)).contains("OWNER").contains("TENANT");
        assertThat(jdbc.queryForObject("select roles_follow_links from society_member where id = ?", Boolean.class, old.getId())).isFalse();
        String flatId = api.flat(admin, api.wing(admin, "B"), "7");
        api.post(admin, "/api/v1/flats/" + flatId + "/owners", owner(FlatApi.existing(old.getId()), "2019-01-01", api.flatVersion(admin, flatId), null)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.invited").value(false));
        assertThat(roles(old)).isEqualTo("OWNER");
        assertThat(statusOf(old)).isEqualTo("ACTIVE");
        assertThat(jdbc.queryForObject("select roles_follow_links from society_member where id = ?", Boolean.class, old.getId())).isTrue();
    }

    @Test
    void theLastOwnerLeavingEndsHisAccessAtOnceButAnAdminWhoMovesOutKeepsHis() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        Member plain = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        LoggedIn plainIn = login.login(plain, "WEB");
        String flatId = api.flat(admin, api.wing(admin, "C"), "1");
        String linkId = FlatApi.read(api.post(admin, "/api/v1/flats/" + flatId + "/owners", owner(FlatApi.existing(plain.getId()), "2019-01-01", api.flatVersion(admin, flatId), null))
                .andExpect(status().isCreated()), "$.link.linkId");
        api.get(plainIn, "/api/v1/me").andExpect(status().isOk());
        Integer lv = FlatApi.readAny(api.get(admin, "/api/v1/flats/" + flatId), "$.ownerHousehold.members[0].version");
        // the preview names him and changes nothing
        api.post(admin, "/api/v1/flats/" + flatId + "/end-preview", "{\"scope\":\"OWNER_HOUSEHOLD\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.losingAccess.length()").value(1)).andExpect(jsonPath("$.endingLinks.length()").value(1));
        assertThat(statusOf(plain)).isEqualTo("ACTIVE");
        api.post(admin, "/api/v1/flats/" + flatId + "/links/" + linkId + "/end", "{\"date\":\"2024-05-01\",\"version\":" + lv + "}").andExpect(status().isOk())
                .andExpect(jsonPath("$.occupancy").value("VACANT")).andExpect(jsonPath("$.ownerHousehold.members.length()").value(0));
        assertThat(statusOf(plain)).isEqualTo("DEACTIVATED");
        assertThat(roles(plain)).isEmpty();
        api.get(plainIn, "/api/v1/me").andExpect(status().isUnauthorized());

        // E-9: an admin who is an owner too keeps his access when he moves out
        String flat2 = api.flat(admin, api.wing(admin, "D"), "1");
        api.post(admin, "/api/v1/flats/" + flat2 + "/owners", owner(FlatApi.existing(admin.member().getId()), "2019-01-01", api.flatVersion(admin, flat2), null)).andExpect(status().isCreated());
        assertThat(roles(admin.member())).contains("OWNER").contains("SOCIETY_ADMIN");
        Integer av = FlatApi.readAny(api.get(admin, "/api/v1/flats/" + flat2), "$.ownerHousehold.members[0].version");
        String adminLink = FlatApi.read(api.get(admin, "/api/v1/flats/" + flat2), "$.ownerHousehold.members[0].linkId");
        api.post(admin, "/api/v1/flats/" + flat2 + "/end-preview", "{\"scope\":\"LINK\",\"linkId\":\"" + adminLink + "\"}").andExpect(jsonPath("$.losingAccess.length()").value(0));
        api.post(admin, "/api/v1/flats/" + flat2 + "/links/" + adminLink + "/end", "{\"date\":\"2024-05-01\",\"version\":" + av + "}").andExpect(status().isOk());
        assertThat(roles(admin.member())).isEqualTo("SOCIETY_ADMIN");
        api.get(admin, "/api/v1/me").andExpect(status().isOk());
    }

    @Test
    void aTransferEndsTheOldHouseholdOnTheDateAndStartsTheNewOwners() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flatId = api.flat(admin, api.wing(admin, "E"), "5");
        Member seller = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        api.post(admin, "/api/v1/flats/" + flatId + "/owners", owner(FlatApi.existing(seller.getId()), "2015-06-01", api.flatVersion(admin, flatId), null)).andExpect(status().isCreated());
        String buyerMobile = TestLogin.randomMobile().e164();
        String body = "{\"date\":\"2024-03-15\",\"newOwners\":[" + FlatApi.newPerson("Dev Shah", buyerMobile) + "],\"primaryIndex\":0,\"flatVersion\":" + api.flatVersion(admin, flatId) + "}";
        api.post(admin, "/api/v1/flats/" + flatId + "/transfer", body).andExpect(status().isOk()).andExpect(jsonPath("$.ownerHousehold.members.length()").value(1))
                .andExpect(jsonPath("$.ownerHousehold.members[0].name").value("Dev Shah")).andExpect(jsonPath("$.ownerHousehold.members[0].movedInOn").value("2024-03-15"));
        assertThat(statusOf(seller)).isEqualTo("DEACTIVATED");
        Map<String, Object> ended = jdbc.queryForMap("select moved_out_on::text d, end_reason from flat_link where member_id = ?", seller.getId());
        assertThat(ended).containsEntry("d", "2024-03-15").containsEntry("end_reason", "TRANSFER");
        // a stale flat version is refused, nothing changes
        api.post(admin, "/api/v1/flats/" + flatId + "/transfer", body).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
        // the date may not be in the future
        String future = "{\"date\":\"2999-01-01\",\"newOwners\":[" + FlatApi.newPerson("Dev Shah", TestLogin.randomMobile().e164()) + "],\"flatVersion\":" + api.flatVersion(admin, flatId) + "}";
        api.post(admin, "/api/v1/flats/" + flatId + "/transfer", future).andExpect(status().isBadRequest());
    }

    @Test
    void everyLinkChangeWritesAnAuditRowWithFromAndToAndNoFullNumber() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flatId = api.flat(admin, api.wing(admin, "F"), "9");
        String mobile = TestLogin.randomMobile().e164();
        api.post(admin, "/api/v1/flats/" + flatId + "/owners", owner(FlatApi.newPerson("Meera Rao", mobile), "2020-04-01", api.flatVersion(admin, flatId), null)).andExpect(status().isCreated());
        Integer lv = FlatApi.readAny(api.get(admin, "/api/v1/flats/" + flatId), "$.ownerHousehold.members[0].version");
        String linkId = FlatApi.read(api.get(admin, "/api/v1/flats/" + flatId), "$.ownerHousehold.members[0].linkId");
        api.post(admin, "/api/v1/flats/" + flatId + "/links/" + linkId + "/end", "{\"date\":\"2024-01-01\",\"version\":" + lv + "}").andExpect(status().isOk());
        List<Map<String, Object>> rows = jdbc.queryForList("select action, detail::text d from audit_log where society_id = ? and target_type = 'flat_link'", admin.society().getId());
        assertThat(rows).extracting(r -> r.get("action")).containsExactlyInAnyOrder("LINK_CREATED", "LINK_ENDED");
        Map<String, Object> ended = rows.stream().filter(r -> "LINK_ENDED".equals(r.get("action"))).findFirst().orElseThrow();
        assertThat((String) ended.get("d")).contains("\"field\": \"residence\"").contains("F-9").contains("movedOutOn").contains("2024-01-01");
        assertThat(rows).allSatisfy(r -> assertThat((String) r.get("d")).doesNotContain(mobile).doesNotContain(mobile.substring(3)));
        // the role change and the end of access are recorded too
        assertThat(jdbc.queryForList("select action from audit_log where society_id = ? and target_type = 'member'", String.class, admin.society().getId()))
                .contains("INVITE", "DEACTIVATED");
    }

    @Test
    void onlyTheAdminMayChangeHouseholdsAndAFlatOrPersonOfAnotherSocietyIsNotFound() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flatId = api.flat(admin, api.wing(admin, "G"), "1");
        long v = api.flatVersion(admin, flatId);
        String body = owner(FlatApi.newPerson("Meera Rao", TestLogin.randomMobile().e164()), "2020-04-01", v, null);
        for (Role role : List.of(Role.TREASURER, Role.COMMITTEE_MEMBER, Role.OWNER, Role.TENANT, Role.FAMILY_MEMBER)) {
            LoggedIn other = login.active(admin.society(), Set.of(role));
            api.post(other, "/api/v1/flats/" + flatId + "/owners", body).andExpect(status().isForbidden());
            api.post(other, "/api/v1/flats/" + flatId + "/end-preview", "{\"scope\":\"OWNER_HOUSEHOLD\"}").andExpect(status().isForbidden());
        }
        // society B: the admin of another society cannot reach this flat, and cannot link a person of this society
        LoggedIn other = login.active(Set.of(Role.SOCIETY_ADMIN));
        api.post(other, "/api/v1/flats/" + flatId + "/owners", body).andExpect(status().isNotFound());
        String otherFlat = api.flat(other, api.wing(other, "H"), "1");
        api.post(other, "/api/v1/flats/" + otherFlat + "/owners", owner(FlatApi.existing(admin.member().getId()), "2020-04-01", api.flatVersion(other, otherFlat), null))
                .andExpect(status().isNotFound());
        // a deactivated person needs the confirmation
        Member gone = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.DEACTIVATED);
        api.post(admin, "/api/v1/flats/" + flatId + "/owners", owner(FlatApi.existing(gone.getId()), "2020-04-01", v, null)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REACTIVATION_NEEDED"));
        api.post(admin, "/api/v1/flats/" + flatId + "/owners", owner("{\"memberId\":\"" + gone.getId() + "\",\"reactivate\":true}", "2020-04-01", v, null)).andExpect(status().isCreated());
        // he never finished the welcome step, so he is Invited again, not Active
        assertThat(statusOf(gone)).isEqualTo("INVITED");
    }

    @Test
    void theSamePersonCannotBeLinkedTwiceToTheSameFlat() throws Exception {
        FlatApi api = api();
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flatId = api.flat(admin, api.wing(admin, "J"), "1");
        Member m = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        api.post(admin, "/api/v1/flats/" + flatId + "/owners", owner(FlatApi.existing(m.getId()), "2020-04-01", api.flatVersion(admin, flatId), null)).andExpect(status().isCreated());
        api.post(admin, "/api/v1/flats/" + flatId + "/owners", owner(FlatApi.existing(m.getId()), "2020-04-01", api.flatVersion(admin, flatId), null)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_LINKED"));
        // both ways of naming the person, or none, are refused with a field error
        api.post(admin, "/api/v1/flats/" + flatId + "/owners", owner("{}", "2020-04-01", api.flatVersion(admin, flatId), null)).andExpect(status().isBadRequest());
    }
}
