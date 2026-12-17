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
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * F-003 US-8 and the flat list: history, corrections, removal by mistake (AC-8.1 to 8.3), occupancy, owner and tenant names, the
 * occupancy filter, search by resident name and number (AC-4.4, E-17, O-F3-4 / SEC-26), "Agreement expired" (AC-6.5), wing counts (AC-3.5).
 */
class FlatHistoryAndListIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    JdbcTemplate jdbc = OwnerJdbc.template();

    private String addOwner(FlatApi api, LoggedIn admin, String flatId, String person, String since) throws Exception {
        return FlatApi.read(api.post(admin, "/api/v1/flats/" + flatId + "/owners", "{\"person\":" + person + ",\"ownerSince\":\"" + since + "\",\"flatVersion\":"
                + api.flatVersion(admin, flatId) + "}").andExpect(status().isCreated()), "$.link.linkId");
    }

    private int linkVersion(FlatApi api, LoggedIn admin, String flatId, String linkId) throws Exception {
        List<Integer> v = FlatApi.readAny(api.get(admin, "/api/v1/flats/" + flatId), "$.ownerHousehold.members[?(@.linkId=='" + linkId + "')].version");
        return v.get(0);
    }

    @Test
    void historyListsEndedLinksNewestFirstAndDatesCanBeCorrected() throws Exception {
        FlatApi api = new FlatApi(mvc);
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flatId = api.flat(admin, api.wing(admin, "A"), "1");
        String first = addOwner(api, admin, flatId, FlatApi.newPerson("First Owner", TestLogin.randomMobile().e164()), "2010-01-01");
        api.post(admin, "/api/v1/flats/" + flatId + "/transfer", "{\"date\":\"2015-06-01\",\"newOwners\":[" + FlatApi.newPerson("Second Owner", TestLogin.randomMobile().e164())
                + "],\"flatVersion\":" + api.flatVersion(admin, flatId) + "}").andExpect(status().isOk());
        api.post(admin, "/api/v1/flats/" + flatId + "/transfer", "{\"date\":\"2020-06-01\",\"newOwners\":[" + FlatApi.newPerson("Third Owner", TestLogin.randomMobile().e164())
                + "],\"flatVersion\":" + api.flatVersion(admin, flatId) + "}").andExpect(status().isOk());
        api.get(admin, "/api/v1/flats/" + flatId + "/history").andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(2))
                .andExpect(jsonPath("$.items[0].name").value("Second Owner")).andExpect(jsonPath("$.items[0].movedOutOn").value("2020-06-01"))
                .andExpect(jsonPath("$.items[0].endReason").value("TRANSFER")).andExpect(jsonPath("$.items[1].name").value("First Owner"))
                .andExpect(jsonPath("$.items[0].mobile").isNotEmpty());
        api.get(admin, "/api/v1/flats/" + flatId + "/history?size=1&page=1").andExpect(jsonPath("$.items.length()").value(1)).andExpect(jsonPath("$.items[0].name").value("First Owner"));
        // a committee member sees the history with masked numbers
        LoggedIn committee = login.active(admin.society(), Set.of(Role.COMMITTEE_MEMBER));
        api.get(committee, "/api/v1/flats/" + flatId + "/history").andExpect(status().isOk()).andExpect(jsonPath("$.items[0].mobile").doesNotExist())
                .andExpect(jsonPath("$.items[0].maskedMobile").isNotEmpty());
        // AC-8.2: correct the dates of the first owner's ended link
        List<Integer> versions = FlatApi.readAny(api.get(admin, "/api/v1/flats/" + flatId + "/history"), "$.items[?(@.linkId=='" + first + "')].version");
        int v = versions.get(0);
        api.put(admin, "/api/v1/flats/" + flatId + "/links/" + first + "/dates", "{\"movedInOn\":\"2011-02-03\",\"movedOutOn\":\"2015-05-31\",\"version\":" + v + "}").andExpect(status().isOk());
        assertThat(jdbc.queryForMap("select moved_in_on::text a, moved_out_on::text b from flat_link where id = ?", UUID.fromString(first))).containsEntry("a", "2011-02-03").containsEntry("b", "2015-05-31");
        api.put(admin, "/api/v1/flats/" + flatId + "/links/" + first + "/dates", "{\"movedInOn\":\"2011-02-03\",\"movedOutOn\":\"2015-05-31\",\"version\":" + v + "}").andExpect(status().isConflict());
        api.put(admin, "/api/v1/flats/" + flatId + "/links/" + first + "/dates", "{\"movedInOn\":\"2016-01-01\",\"movedOutOn\":\"2015-05-31\",\"version\":" + (v + 1) + "}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[?(@.field=='movedOutOn')]").isNotEmpty());
        // a current link keeps no move-out date
        String current = FlatApi.read(api.get(admin, "/api/v1/flats/" + flatId), "$.ownerHousehold.members[0].linkId");
        int cv = linkVersion(api, admin, flatId, current);
        api.put(admin, "/api/v1/flats/" + flatId + "/links/" + current + "/dates", "{\"movedInOn\":\"2020-06-02\",\"movedOutOn\":\"2021-01-01\",\"version\":" + cv + "}").andExpect(status().isBadRequest());
        api.put(admin, "/api/v1/flats/" + flatId + "/links/" + current + "/dates", "{\"movedInOn\":\"2020-06-02\",\"version\":" + cv + "}").andExpect(status().isOk())
                .andExpect(jsonPath("$.ownerHousehold.members[0].movedInOn").value("2020-06-02"));
        assertThat(jdbc.queryForList("select action from audit_log where society_id = ? and action = 'LINK_DATES_CORRECTED'", String.class, admin.society().getId())).hasSize(2);
    }

    @Test
    void aLinkEnteredByMistakeDisappearsAndTheFlatCanBeDeletedAgain() throws Exception {
        FlatApi api = new FlatApi(mvc);
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flatId = api.flat(admin, api.wing(admin, "B"), "1");
        Member wrong = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        String link = addOwner(api, admin, flatId, FlatApi.existing(wrong.getId()), "2020-01-01");
        api.get(admin, "/api/v1/flats/" + flatId).andExpect(jsonPath("$.hasHistory").value(true));
        // a stale version is refused
        api.delete(admin, "/api/v1/flats/" + flatId + "/links/" + link + "?version=99").andExpect(status().isConflict());
        api.delete(admin, "/api/v1/flats/" + flatId + "/links/" + link + "?version=" + linkVersion(api, admin, flatId, link)).andExpect(status().isOk())
                .andExpect(jsonPath("$.hasHistory").value(false)).andExpect(jsonPath("$.ownerHousehold.members.length()").value(0));
        api.get(admin, "/api/v1/flats/" + flatId + "/history").andExpect(jsonPath("$.totalItems").value(0));
        assertThat(jdbc.queryForObject("select status from society_member where id = ?", String.class, wrong.getId())).isEqualTo("DEACTIVATED");
        assertThat(jdbc.queryForList("select action from audit_log where society_id = ? and target_type = 'flat_link'", String.class, admin.society().getId()))
                .containsExactlyInAnyOrder("LINK_CREATED", "LINK_REMOVED_BY_MISTAKE");
        api.delete(admin, "/api/v1/flats/" + flatId + "?version=" + api.flatVersion(admin, flatId)).andExpect(status().isNoContent());
    }

    @Test
    void thePrimaryOwnerCannotBeRemovedWhileAnotherStaysAndTheLastTenantTakesTheTenancyWithHim() throws Exception {
        FlatApi api = new FlatApi(mvc);
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flatId = api.flat(admin, api.wing(admin, "C"), "1");
        String primary = addOwner(api, admin, flatId, FlatApi.newPerson("Primary Owner", TestLogin.randomMobile().e164()), "2020-01-01");
        addOwner(api, admin, flatId, FlatApi.newPerson("Second Owner", TestLogin.randomMobile().e164()), "2020-01-01");
        api.delete(admin, "/api/v1/flats/" + flatId + "/links/" + primary + "?version=" + linkVersion(api, admin, flatId, primary)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PRIMARY_MUST_CHANGE"));
        // a tenant who was entered by mistake: the tenancy goes with him and a new one can be recorded
        String flat2 = api.flat(admin, api.wing(admin, "D"), "1");
        api.post(admin, "/api/v1/flats/" + flat2 + "/tenancy", "{\"tenants\":[" + FlatApi.newPerson("Wrong Tenant", TestLogin.randomMobile().e164()) + "],\"movedInOn\":\"2024-02-01\",\"flatVersion\":"
                + api.flatVersion(admin, flat2) + "}").andExpect(status().isCreated());
        String tenantLink = FlatApi.read(api.get(admin, "/api/v1/flats/" + flat2), "$.tenantHousehold.members[0].linkId");
        Integer lv = FlatApi.readAny(api.get(admin, "/api/v1/flats/" + flat2), "$.tenantHousehold.members[0].version");
        api.delete(admin, "/api/v1/flats/" + flat2 + "/links/" + tenantLink + "?version=" + lv).andExpect(status().isOk()).andExpect(jsonPath("$.tenantHousehold").doesNotExist())
                .andExpect(jsonPath("$.occupancy").value("VACANT"));
        assertThat(jdbc.queryForObject("select count(*) from tenancy where flat_id = ? and deleted_at is null", Long.class, UUID.fromString(flat2))).isZero();
        api.post(admin, "/api/v1/flats/" + flat2 + "/tenancy", "{\"tenants\":[" + FlatApi.newPerson("Right Tenant", TestLogin.randomMobile().e164()) + "],\"movedInOn\":\"2024-02-01\",\"flatVersion\":"
                + api.flatVersion(admin, flat2) + "}").andExpect(status().isCreated());
    }

    @Test
    void theFlatListShowsOccupancyOwnerAndTenantFiltersByOccupancyAndSearchesByResident() throws Exception {
        FlatApi api = new FlatApi(mvc);
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String wing = api.wing(admin, "L");
        String ownerFlat = api.flat(admin, wing, "1");
        String rentedFlat = api.flat(admin, wing, "2");
        String emptyFlat = api.flat(admin, wing, "3");
        String ownerMobile = TestLogin.randomMobile().e164();
        addOwner(api, admin, ownerFlat, FlatApi.newPerson("Meera Rao", ownerMobile), "2020-01-01");
        addOwner(api, admin, rentedFlat, FlatApi.newPerson("Landlord Shah", TestLogin.randomMobile().e164()), "2020-01-01");
        api.post(admin, "/api/v1/flats/" + rentedFlat + "/tenancy", "{\"tenants\":[" + FlatApi.newPerson("Nisha Iyer", TestLogin.randomMobile().e164())
                + "],\"movedInOn\":\"2024-02-01\",\"agreementStart\":\"2024-02-01\",\"agreementEnd\":\"2024-12-31\",\"flatVersion\":" + api.flatVersion(admin, rentedFlat) + "}").andExpect(status().isCreated());
        api.get(admin, "/api/v1/flats?wingId=" + wing).andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.items[0].occupancy").value("OWNER_OCCUPIED")).andExpect(jsonPath("$.items[0].primaryOwnerName").value("Meera Rao"))
                .andExpect(jsonPath("$.items[1].occupancy").value("RENTED")).andExpect(jsonPath("$.items[1].tenantName").value("Nisha Iyer"))
                .andExpect(jsonPath("$.items[1].agreementExpired").value(true)).andExpect(jsonPath("$.items[1].primaryOwnerName").value("Landlord Shah"))
                .andExpect(jsonPath("$.items[2].occupancy").value("VACANT")).andExpect(jsonPath("$.items[2].primaryOwnerName").doesNotExist());
        api.get(admin, "/api/v1/flats?wingId=" + wing + "&occupancy=RENTED").andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].label").value("L-2"));
        api.get(admin, "/api/v1/flats?wingId=" + wing + "&occupancy=OWNER_OCCUPIED").andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].label").value("L-1"));
        api.get(admin, "/api/v1/flats?wingId=" + wing + "&occupancy=VACANT").andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].label").value("L-3"));
        api.get(admin, "/api/v1/flats?occupancy=SOMETIMES").andExpect(status().isBadRequest());
        // AC-3.5: the wing counts
        api.get(admin, "/api/v1/wings/" + wing).andExpect(jsonPath("$.flatCount").value(3)).andExpect(jsonPath("$.occupiedFlatCount").value(2));
        // search by the name of a person with a current link, and by number (E-17)
        api.get(admin, "/api/v1/flats?search=nisha").andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].label").value("L-2"));
        api.get(admin, "/api/v1/flats?search=" + ownerMobile.substring(3)).andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].label").value("L-1"));
        // an ended resident is no longer found
        api.post(admin, "/api/v1/flats/" + ownerFlat + "/transfer", "{\"date\":\"2024-03-01\",\"newOwners\":[" + FlatApi.newPerson("Dev Shah", TestLogin.randomMobile().e164())
                + "],\"flatVersion\":" + api.flatVersion(admin, ownerFlat) + "}").andExpect(status().isOk());
        api.get(admin, "/api/v1/flats?search=meera").andExpect(jsonPath("$.totalItems").value(0));
        api.get(admin, "/api/v1/flats?search=dev").andExpect(jsonPath("$.totalItems").value(1));
    }

    @Test
    void aCommitteeMemberCannotConfirmAGuessedNumberOnTheFlatSearch() throws Exception {
        FlatApi api = new FlatApi(mvc);
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String flatId = api.flat(admin, api.wing(admin, "M"), "1");
        String mobile = TestLogin.randomMobile().e164();
        addOwner(api, admin, flatId, FlatApi.newPerson("Meera Rao", mobile), "2020-01-01");
        LoggedIn committee = login.active(admin.society(), Set.of(Role.COMMITTEE_MEMBER));
        // the full number, in any form, finds nobody: it would confirm a guess of the six digits that are hidden (SEC-26)
        for (String guess : List.of(mobile, mobile.substring(3), mobile.substring(1), "+91 " + mobile.substring(3, 8) + " " + mobile.substring(8), mobile.substring(4))) {
            api.get(committee, "/api/v1/flats?search=" + guess.replace("+", "%2B").replace(" ", "%20")).andExpect(jsonPath("$.totalItems").value(0));
        }
        // the last four digits, as the list shows them, find the flat; the treasurer may use the whole number
        api.get(committee, "/api/v1/flats?search=" + mobile.substring(mobile.length() - 4)).andExpect(jsonPath("$.totalItems").value(1));
        LoggedIn treasurer = login.active(admin.society(), Set.of(Role.TREASURER));
        api.get(treasurer, "/api/v1/flats?search=" + mobile.substring(3)).andExpect(jsonPath("$.totalItems").value(1));
        // a flat of another society is not found in the history
        LoggedIn other = login.active(Set.of(Role.SOCIETY_ADMIN));
        api.get(other, "/api/v1/flats/" + flatId + "/history").andExpect(status().isNotFound());
    }
}
