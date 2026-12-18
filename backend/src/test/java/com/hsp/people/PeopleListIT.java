package com.hsp.people;

import com.hsp.common.testsupport.OwnerJdbc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.hsp.society.entity.Society;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** T-13: AC-6.1 (list, search, filters, paging, sorting), AC-3.4 (another society), the view rights of design 4a and the number search rule. */
class PeopleListIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    JdbcTemplate jdbc = OwnerJdbc.template();

    private ResultActions list(LoggedIn in, String query) throws Exception {
        return mvc.perform(get(java.net.URI.create("/api/v1/people" + query)).header("Authorization", in.bearer()));
    }

    private Member person(Society society, String name, Set<Role> roles, MemberStatus status) {
        return login.member(society, TestLogin.randomMobile(), name, roles, status);
    }

    @Test
    void anAdminSeesTheListWithMaskedNumbersSortedByNameAndWithTheInviter() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        Society s = admin.society();
        Member zed = person(s, "Zed Kulkarni", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        person(s, "amit Shah", Set.of(Role.TENANT), MemberStatus.ACTIVE);
        jdbc.update("update society_member set invited_by = ? where id = ?", admin.person().getId(), zed.getId());
        list(admin, "").andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(3))
                .andExpect(jsonPath("$.page").value(0)).andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.items[0].name").value("amit Shah"))
                .andExpect(jsonPath("$.items[1].name").value("Test Person"))
                .andExpect(jsonPath("$.items[2].name").value("Zed Kulkarni"))
                .andExpect(jsonPath("$.items[2].invitedByName").value("Test Person"))
                .andExpect(jsonPath("$.items[2].maskedMobile").value(zed.getPerson().getMobile().masked()))
                .andExpect(jsonPath("$.items[2].roles[0]").value("OWNER"))
                .andExpect(jsonPath("$.items[2].status").value("ACTIVE"))
                .andExpect(jsonPath("$.items[2].flatLabels.length()").value(0))
                .andExpect(jsonPath("$.items[2].legacyFlatLabel").value("A-101"))
                .andExpect(jsonPath("$.items[2].mobile").doesNotExist());
    }

    @Test
    void searchByNameAndFlatLabelIgnoresCaseAndTreatsPercentAndUnderscoreAsText() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        Society s = admin.society();
        Member a = person(s, "Meera Joshi", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        person(s, "Rohit 100% Real", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        person(s, "Rohit 100 Real", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        jdbc.update("update society_member set flat_label = 'B-204' where id = ?", a.getId());
        list(admin, "?search=MEERA").andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].name").value("Meera Joshi"));
        list(admin, "?search=b-204").andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].name").value("Meera Joshi"));
        list(admin, "?search=100%25").andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].name").value("Rohit 100% Real"));
        list(admin, "?search=ro_it").andExpect(jsonPath("$.totalItems").value(0));
        list(admin, "?search=nobody").andExpect(jsonPath("$.totalItems").value(0)).andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    void filtersByRoleAndByStatusIncludingExpiredInvites() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        Society s = admin.society();
        person(s, "Owner One", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        Member both = person(s, "Both Roles", Set.of(Role.OWNER, Role.TREASURER), MemberStatus.ACTIVE);
        Member invited = person(s, "Invited Fresh", Set.of(Role.TENANT), MemberStatus.INVITED);
        Member expired = person(s, "Invited Old", Set.of(Role.TENANT), MemberStatus.INVITED);
        Member off = person(s, "Gone Away", Set.of(Role.OWNER), MemberStatus.DEACTIVATED);
        jdbc.update("update society_member set invite_expires_at = now() - interval '1 day' where id = ?", expired.getId());
        list(admin, "?role=TREASURER").andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].id").value(both.getId().toString()));
        list(admin, "?role=OWNER").andExpect(jsonPath("$.totalItems").value(3));
        list(admin, "?role=SOCIETY_ADMIN").andExpect(jsonPath("$.totalItems").value(1));
        list(admin, "?status=INVITED").andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].id").value(invited.getId().toString()))
                .andExpect(jsonPath("$.items[0].status").value("INVITED"));
        list(admin, "?status=INVITE_EXPIRED").andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].id").value(expired.getId().toString()))
                .andExpect(jsonPath("$.items[0].status").value("INVITE_EXPIRED"));
        list(admin, "?status=DEACTIVATED").andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].id").value(off.getId().toString()));
        list(admin, "?status=ACTIVE&role=OWNER&search=both").andExpect(jsonPath("$.totalItems").value(1));
        list(admin, "?status=BOGUS").andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("status"));
        list(admin, "?role=SUPER_ADMIN").andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("role"));
        list(admin, "?role=SECURITY_GUARD").andExpect(status().isBadRequest());
        list(admin, "?search=" + "x".repeat(101)).andExpect(status().isBadRequest());
    }

    @Test
    void pagingAndSortingWork() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        Society s = admin.society();
        for (int i = 0; i < 24; i++) {
            person(s, String.format("Person %02d", i), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        }
        list(admin, "").andExpect(jsonPath("$.items.length()").value(20)).andExpect(jsonPath("$.totalItems").value(25));
        list(admin, "?page=1").andExpect(jsonPath("$.items.length()").value(5)).andExpect(jsonPath("$.page").value(1));
        list(admin, "?size=5&sort=name,desc").andExpect(jsonPath("$.items[0].name").value("Test Person"))
                .andExpect(jsonPath("$.items[1].name").value("Person 23"));
        list(admin, "?size=3&sort=invitedAt,desc&sort=name").andExpect(status().isOk());
        list(admin, "?sort=flatLabel").andExpect(status().isBadRequest()); // the old free label is not a sort key any more (F-003 design 3.9)
        list(admin, "?sort=mobile").andExpect(status().isBadRequest());
        list(admin, "?sort=person.name").andExpect(status().isBadRequest());
        list(admin, "?size=101").andExpect(status().isBadRequest());
    }

    @Test
    void withoutTheRightToSeeNumbersOnlyTheWholeNumberOrItsLastFourDigitsFindAPerson() throws Exception {
        LoggedIn committee = login.active(Set.of(Role.COMMITTEE_MEMBER));
        Society s = committee.society();
        MobileNumber number = MobileNumber.of("9812345678");
        Member target = login.member(s, number, "Target Person", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        String id = target.getId().toString();
        list(committee, "?search=5678").andExpect(jsonPath("$.items[?(@.id=='" + id + "')]").exists());
        list(committee, "?search=78").andExpect(jsonPath("$.items[?(@.id=='" + id + "')]").exists());
        list(committee, "?search=9812345678").andExpect(jsonPath("$.items[?(@.id=='" + id + "')]").doesNotExist());
        list(committee, "?search=%2B91%2098123%2045678").andExpect(jsonPath("$.items[?(@.id=='" + id + "')]").doesNotExist());
        // SEC-26: the complete number in any form, a part in the middle or five digits would let somebody find a number digit by digit
        list(committee, "?search=2345").andExpect(jsonPath("$.items[?(@.id=='" + id + "')]").doesNotExist());
        list(committee, "?search=45678").andExpect(jsonPath("$.items[?(@.id=='" + id + "')]").doesNotExist());
        list(committee, "?search=981234567").andExpect(jsonPath("$.items[?(@.id=='" + id + "')]").doesNotExist());
        // the treasurer may see full numbers and so finds by any part
        LoggedIn treasurer = login.active(s, Set.of(Role.TREASURER));
        list(treasurer, "?search=2345").andExpect(jsonPath("$.items[?(@.id=='" + id + "')]").exists());
        list(treasurer, "?search=98123").andExpect(jsonPath("$.items[?(@.id=='" + id + "')]").exists());
    }

    @Test
    void detailsShowTheFullNumberOnlyToThoseWhoMaySeeIt() throws Exception {
        LoggedIn committee = login.active(Set.of(Role.COMMITTEE_MEMBER));
        Society s = committee.society();
        Member target = person(s, "Target Person", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        String path = "/api/v1/people/" + target.getId();
        mvc.perform(get(path).header("Authorization", committee.bearer())).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(target.getId().toString())).andExpect(jsonPath("$.name").value("Target Person"))
                .andExpect(jsonPath("$.mobile").doesNotExist()).andExpect(jsonPath("$.maskedMobile").value(target.getPerson().getMobile().masked()))
                .andExpect(jsonPath("$.self").value(false)).andExpect(jsonPath("$.version").value(target.getVersion()))
                .andExpect(jsonPath("$.email").doesNotExist());
        LoggedIn treasurer = login.active(s, Set.of(Role.TREASURER));
        mvc.perform(get(path).header("Authorization", treasurer.bearer())).andExpect(status().isOk())
                .andExpect(jsonPath("$.mobile").value(target.getPerson().getMobile().e164()));
        mvc.perform(get("/api/v1/people/" + treasurer.member().getId()).header("Authorization", treasurer.bearer()))
                .andExpect(jsonPath("$.self").value(true));
        mvc.perform(get("/api/v1/people/" + java.util.UUID.randomUUID()).header("Authorization", committee.bearer())).andExpect(status().isNotFound());
    }

    @Test
    void anotherSocietyIsNeverVisibleNotInTheListNotInSearchAndNotByKnownId() throws Exception {
        LoggedIn a = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn b = login.active(Set.of(Role.SOCIETY_ADMIN));
        Member inB = person(b.society(), "Secret Person B", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        list(a, "").andExpect(jsonPath("$.totalItems").value(1));
        list(a, "?search=Secret").andExpect(jsonPath("$.totalItems").value(0));
        list(a, "?search=" + inB.getPerson().getMobile().e164().substring(3)).andExpect(jsonPath("$.totalItems").value(0));
        mvc.perform(get("/api/v1/people/" + inB.getId()).header("Authorization", a.bearer())).andExpect(status().isNotFound());
    }

    @Test
    void onlyThoseWithPeopleViewMayRead() throws Exception {
        mvc.perform(get("/api/v1/people")).andExpect(status().isUnauthorized());
        for (Role role : Set.of(Role.OWNER, Role.TENANT, Role.FAMILY_MEMBER)) {
            LoggedIn in = login.active(Set.of(role));
            list(in, "").andExpect(status().isForbidden());
            mvc.perform(get("/api/v1/people/" + in.member().getId()).header("Authorization", in.bearer())).andExpect(status().isForbidden());
        }
        // an invited admin has no people rights until the welcome step
        var society = login.society();
        LoggedIn invited = login.login(login.member(society, Set.of(Role.SOCIETY_ADMIN), MemberStatus.INVITED), "WEB");
        list(invited, "").andExpect(status().isForbidden());
        assertThat(list(login.active(Set.of(Role.COMMITTEE_MEMBER)), "")).isNotNull();
    }
}
