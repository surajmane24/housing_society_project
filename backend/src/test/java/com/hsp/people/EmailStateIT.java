package com.hsp.people;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** F-025 T-C5: who sees the state of an address and who sees the address (AC-7.5, 9.1, 9.2), and the number behind the hint. */
class EmailStateIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    JdbcTemplate jdbc = OwnerJdbc.template();

    private ResultActions read(LoggedIn who, String path) throws Exception {
        return mvc.perform(get("/api/v1/people" + path).header("Authorization", who.bearer()));
    }

    private static String body(ResultActions r) throws Exception {
        return r.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private Member member(LoggedIn admin, String name, Role role, MemberStatus status) {
        return login.member(admin.society(), TestLogin.randomMobile(), name, Set.of(role), status);
    }

    @Test
    void theCommitteeSeesTheStateAndOnlyTheSocietyAdminTheAddress() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        Member confirmed = member(admin, "Confirmed Person", Role.OWNER, MemberStatus.ACTIVE);
        jdbc.update("update person set email_confirmed_at = now() where id = ?", confirmed.getPersonId());
        Member open = member(admin, "Open Person", Role.OWNER, MemberStatus.ACTIVE);
        Member missing = member(admin, "Missing Person", Role.OWNER, MemberStatus.ACTIVE);
        TestPeople.withoutAddress(jdbc, missing.getPersonId());
        String address = TestPeople.emailOf(confirmed.getPerson().getMobile());

        for (Role role : List.of(Role.SOCIETY_ADMIN, Role.TREASURER, Role.COMMITTEE_MEMBER)) {
            LoggedIn who = login.login(login.member(admin.society(), Set.of(role), MemberStatus.ACTIVE), "WEB");
            read(who, "?emailState=CONFIRMED&search=Person&role=OWNER").andExpect(jsonPath("$.items.length()").value(1)).andExpect(jsonPath("$.items[0].name").value("Confirmed Person"))
                    .andExpect(jsonPath("$.items[0].emailState").value("CONFIRMED"));
            read(who, "?emailState=NOT_CONFIRMED&role=OWNER").andExpect(jsonPath("$.items.length()").value(1)).andExpect(jsonPath("$.items[0].name").value("Open Person"));
            read(who, "?emailState=MISSING").andExpect(jsonPath("$.items.length()").value(1)).andExpect(jsonPath("$.items[0].emailState").value("MISSING"));
            read(who, "?emailState=bogus").andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("emailState"));
            assertThat(body(read(who, "?size=50"))).as("no address in a list, for nobody").doesNotContain("@");
            // the search does not find an address either, so nobody can guess it
            read(who, "?search=" + address.substring(0, 8)).andExpect(jsonPath("$.items.length()").value(0));

            String details = body(read(who, "/" + confirmed.getId()));
            assertThat(details).contains("\"emailState\":\"CONFIRMED\"");
            if (role == Role.SOCIETY_ADMIN) {
                assertThat(details).contains(address);
                read(who, "/" + missing.getId()).andExpect(jsonPath("$.email").doesNotExist()).andExpect(jsonPath("$.emailState").value("MISSING"));
            } else {
                assertThat(details).as(role.name()).doesNotContain("@");
            }
            read(who, "/" + open.getId()).andExpect(jsonPath("$.emailState").value("NOT_CONFIRMED"));
        }
    }

    @Test
    void theSummaryCountsThePeopleOfTheSocietyWhoCannotLogIn() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn other = login.active(Set.of(Role.SOCIETY_ADMIN));
        read(admin, "/email-summary").andExpect(status().isOk()).andExpect(jsonPath("$.cannotLogIn").value(0));
        Member active = member(admin, "Active One", Role.OWNER, MemberStatus.ACTIVE);
        Member invited = member(admin, "Invited One", Role.OWNER, MemberStatus.INVITED);
        Member expired = member(admin, "Expired One", Role.OWNER, MemberStatus.INVITED);
        Member gone = member(admin, "Gone One", Role.OWNER, MemberStatus.DEACTIVATED);
        for (Member m : List.of(active, invited, expired, gone)) {
            TestPeople.withoutAddress(jdbc, m.getPersonId());
        }
        jdbc.update("update society_member set invite_expires_at = now() - interval '1 day' where id = ?", expired.getId());
        read(admin, "/email-summary").andExpect(jsonPath("$.cannotLogIn").value(2));
        read(other, "/email-summary").andExpect(jsonPath("$.cannotLogIn").value(0));
        // a resident reads nobody, also not himself, on this path
        LoggedIn owner = login.login(login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE), "WEB");
        read(owner, "/email-summary").andExpect(status().isForbidden());
        read(other, "/" + active.getId()).andExpect(status().isNotFound());
    }
}
