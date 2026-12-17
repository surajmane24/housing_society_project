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
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * F-003 T-24: My flats (US-9, AC-9.1 to 9.6) and the people screens after the upgrade (design 3.9, AC-8.4, AC-10.3, AC-10.5, D-2).
 */
class MyFlatsAndPeopleIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    JdbcTemplate jdbc = OwnerJdbc.template();

    private void addOwner(FlatApi api, LoggedIn admin, String flatId, Member owner) throws Exception {
        api.post(admin, "/api/v1/flats/" + flatId + "/owners", "{\"person\":" + FlatApi.existing(owner.getId()) + ",\"ownerSince\":\"2020-01-01\",\"flatVersion\":"
                + api.flatVersion(admin, flatId) + "}").andExpect(status().isCreated());
    }

    @Test
    void aResidentSeesOnlyHisOwnCurrentFlatsAndEveryOtherFlatIsA404() throws Exception {
        FlatApi api = new FlatApi(mvc);
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String wing = api.wing(admin, "A");
        String mine = api.flat(admin, wing, "1");
        String past = api.flat(admin, wing, "2");
        String neighbour = api.flat(admin, wing, "3");
        Member owner = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        addOwner(api, admin, mine, owner);
        addOwner(api, admin, past, owner);
        api.post(admin, "/api/v1/flats/" + past + "/transfer", "{\"date\":\"2024-01-01\",\"newOwners\":[" + FlatApi.newPerson("New Owner", TestLogin.randomMobile().e164())
                + "],\"flatVersion\":" + api.flatVersion(admin, past) + "}").andExpect(status().isOk());
        LoggedIn me = login.login(owner, "WEB");
        api.get(me, "/api/v1/my-flats").andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].label").value("A-1"))
                .andExpect(jsonPath("$[0].head").value(true)).andExpect(jsonPath("$[0].myRelation").value("OWNER"));
        api.get(me, "/api/v1/my-flats/" + mine).andExpect(status().isOk()).andExpect(jsonPath("$.flatId").value(mine));
        // AC-9.4: a flat of the past, a neighbour's flat, a flat of another society and a made-up id are all the same answer
        for (String other : new String[] {past, neighbour, java.util.UUID.randomUUID().toString()}) {
            api.get(me, "/api/v1/my-flats/" + other).andExpect(status().isNotFound());
        }
        LoggedIn otherAdmin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String foreign = api.flat(otherAdmin, api.wing(otherAdmin, "A"), "1");
        api.get(me, "/api/v1/my-flats/" + foreign).andExpect(status().isNotFound());
        // a committee member without a resident role has no flats (the screen is for residents)
        LoggedIn committee = login.active(admin.society(), Set.of(Role.COMMITTEE_MEMBER));
        api.get(committee, "/api/v1/my-flats").andExpect(status().isForbidden());
        // AC-9.6: /me shows the labels of the current flats
        api.get(me, "/api/v1/me").andExpect(jsonPath("$.flatLabels.length()").value(1)).andExpect(jsonPath("$.flatLabels[0]").value("A-1"));
    }

    @Test
    void thePeopleListAndDetailsShowFlatsFromLinksAndTheOldLabelOnlyWhileNotLinked() throws Exception {
        FlatApi api = new FlatApi(mvc);
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        String wing = api.wing(admin, "B");
        String f1 = api.flat(admin, wing, "1");
        String f2 = api.flat(admin, wing, "2");
        Member linked = login.member(admin.society(), TestLogin.randomMobile(), "Linked Lena", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        Member notLinked = login.member(admin.society(), TestLogin.randomMobile(), "Old Oscar", Set.of(Role.TENANT), MemberStatus.ACTIVE);
        jdbc.update("update society_member set flat_label = 'Zeta-77' where id = ?", notLinked.getId());
        jdbc.update("update society_member set flat_label = 'Zeta-88' where id = ?", linked.getId());
        addOwner(api, admin, f1, linked);
        addOwner(api, admin, f2, linked);
        api.post(admin, "/api/v1/flats/" + f2 + "/transfer", "{\"date\":\"2024-01-01\",\"newOwners\":[" + FlatApi.newPerson("Next Owner", TestLogin.randomMobile().e164())
                + "],\"flatVersion\":" + api.flatVersion(admin, f2) + "}").andExpect(status().isOk());
        api.get(admin, "/api/v1/people?search=Lena").andExpect(jsonPath("$.items[0].flatLabels[0]").value("B-1")).andExpect(jsonPath("$.items[0].flatLabels.length()").value(1))
                .andExpect(jsonPath("$.items[0].legacyFlatLabel").doesNotExist());
        api.get(admin, "/api/v1/people?search=Oscar").andExpect(jsonPath("$.items[0].flatLabels.length()").value(0))
                .andExpect(jsonPath("$.items[0].legacyFlatLabel").value("Zeta-77"));
        // D-2: the old label is searched only for people who are not linked; a current flat label finds nobody
        api.get(admin, "/api/v1/people?search=Zeta-77").andExpect(jsonPath("$.totalItems").value(1));
        api.get(admin, "/api/v1/people?search=Zeta-88").andExpect(jsonPath("$.totalItems").value(0));
        // AC-10.5: "not linked" and "linked"
        api.get(admin, "/api/v1/people?linked=false").andExpect(jsonPath("$.items[?(@.name=='Old Oscar')]").isNotEmpty())
                .andExpect(jsonPath("$.items[?(@.name=='Linked Lena')]").isEmpty());
        api.get(admin, "/api/v1/people?linked=true").andExpect(jsonPath("$.items[?(@.name=='Linked Lena')]").isNotEmpty())
                .andExpect(jsonPath("$.items[?(@.name=='Old Oscar')]").isEmpty());
        // AC-8.4: details list the current flat first, then the past one
        api.get(admin, "/api/v1/people/" + linked.getId()).andExpect(jsonPath("$.residences.length()").value(2))
                .andExpect(jsonPath("$.residences[0].label").value("B-1")).andExpect(jsonPath("$.residences[0].current").value(true))
                .andExpect(jsonPath("$.residences[1].label").value("B-2")).andExpect(jsonPath("$.residences[1].current").value(false))
                .andExpect(jsonPath("$.residences[1].movedOutOn").value("2024-01-01")).andExpect(jsonPath("$.legacyFlatLabel").doesNotExist());
        api.get(admin, "/api/v1/people/" + notLinked.getId()).andExpect(jsonPath("$.residences.length()").value(0)).andExpect(jsonPath("$.legacyFlatLabel").value("Zeta-77"));
        assertThat(jdbc.queryForObject("select roles_follow_links from society_member where id = ?", Boolean.class, notLinked.getId())).isFalse();
    }
}
