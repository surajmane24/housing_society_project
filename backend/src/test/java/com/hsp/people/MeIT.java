package com.hsp.people;

import com.hsp.common.testsupport.OwnerJdbc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.MemberStatus;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** AC-1.2, AC-4.5 (data part), AC-5.6, AC-7.1, AC-7.4 (activation part), AC-7.6: GET /me and POST /me/activation. */
class MeIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    JdbcTemplate jdbc = OwnerJdbc.template();

    private LoggedIn invited(Set<Role> roles) {
        var society = login.society();
        return login.login(login.member(society, roles, MemberStatus.INVITED), "WEB");
    }

    private ResultActions activate(LoggedIn in, String body) throws Exception {
        return mvc.perform(post("/api/v1/me/activation").header("Authorization", in.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void meShowsMyProfileSocietyRolesAndRights() throws Exception {
        LoggedIn in = login.active(Set.of(Role.OWNER, Role.TREASURER));
        mvc.perform(get("/api/v1/me").header("Authorization", in.bearer())).andExpect(status().isOk())
                .andExpect(jsonPath("$.memberId").value(in.member().getId().toString()))
                .andExpect(jsonPath("$.personId").value(in.person().getId().toString()))
                .andExpect(jsonPath("$.name").value("Test Person"))
                .andExpect(jsonPath("$.mobile").value(in.person().getMobile().e164()))
                .andExpect(jsonPath("$.language").value("en"))
                .andExpect(jsonPath("$.society.id").value(in.society().getId().toString()))
                .andExpect(jsonPath("$.society.name").value(in.society().getName()))
                .andExpect(jsonPath("$.flatLabels[0]").value("A-101")) // AC-9.6: the old label while not linked
                .andExpect(jsonPath("$.roles[0]").value("OWNER")).andExpect(jsonPath("$.roles[1]").value("TREASURER"))
                .andExpect(jsonPath("$.permissions[?(@=='PEOPLE_VIEW_MOBILE')]").exists())
                .andExpect(jsonPath("$.permissions[?(@=='PEOPLE_INVITE')]").doesNotExist())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.webAppUrl").value("http://localhost:3000"))
                .andExpect(jsonPath("$.version").isNumber());
    }

    @Test
    void meNeedsALoginAndIgnoresAnyIdTheCallerAdds() throws Exception {
        mvc.perform(get("/api/v1/me")).andExpect(status().isUnauthorized());
        LoggedIn me = login.active(Set.of(Role.OWNER));
        LoggedIn other = login.active(Set.of(Role.OWNER));
        mvc.perform(get("/api/v1/me").param("id", other.member().getId().toString()).param("personId", other.person().getId().toString())
                        .header("Authorization", me.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.memberId").value(me.member().getId().toString()));
        // there is no path with an id (AC-7.6)
        mvc.perform(get("/api/v1/me/" + other.member().getId()).header("Authorization", me.bearer())).andExpect(status().isNotFound());
    }

    @Test
    void anInvitedPersonSeesTheProfileWithoutPeopleRights() throws Exception {
        LoggedIn in = invited(Set.of(Role.SOCIETY_ADMIN));
        mvc.perform(get("/api/v1/me").header("Authorization", in.bearer())).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INVITED")).andExpect(jsonPath("$.permissions.length()").value(2))
                .andExpect(jsonPath("$.society.name").isNotEmpty());
    }

    @Test
    void theWelcomeStepMakesThePersonActiveAndGivesTheRightsOfTheRoles() throws Exception {
        LoggedIn in = invited(Set.of(Role.SOCIETY_ADMIN));
        long version = in.member().getVersion();
        activate(in, "{\"name\":\"  Asha Patil \",\"language\":\"mr\",\"version\":" + version + "}").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE")).andExpect(jsonPath("$.name").value("Asha Patil"))
                .andExpect(jsonPath("$.language").value("mr")).andExpect(jsonPath("$.permissions[?(@=='PEOPLE_INVITE')]").exists())
                .andExpect(jsonPath("$.version").value(version + 1));
        // the next request already has the new rights, with the same token (BR-9)
        mvc.perform(get("/api/v1/_probe/people-view").header("Authorization", in.bearer())).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select activated_at is not null from society_member where id = ?", Boolean.class, in.member().getId())).isTrue();
        assertThat(jdbc.queryForObject("select count(*) from audit_log where action = 'ACTIVATED' and actor = ?", Integer.class, in.person().getId().toString())).isEqualTo(1);
        assertThat(jdbc.queryForObject("select updated_by from person where id = ?", String.class, in.person().getId())).isEqualTo(in.person().getId().toString());
    }

    @Test
    void theWelcomeStepWorksOnlyOnceAndOnlyForAnInvitedPerson() throws Exception {
        LoggedIn in = invited(Set.of(Role.OWNER));
        long version = in.member().getVersion();
        activate(in, "{\"name\":\"Asha Patil\",\"language\":\"en\",\"version\":" + version + "}").andExpect(status().isOk());
        activate(in, "{\"name\":\"Asha Patil\",\"language\":\"en\",\"version\":" + (version + 1) + "}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));
        LoggedIn active = login.active(Set.of(Role.OWNER));
        activate(active, "{\"name\":\"Asha Patil\",\"language\":\"en\",\"version\":0}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));
    }

    @Test
    void anOldVersionIsRefused() throws Exception {
        LoggedIn in = invited(Set.of(Role.OWNER));
        activate(in, "{\"name\":\"Asha Patil\",\"language\":\"en\",\"version\":" + (in.member().getVersion() + 5) + "}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
        assertThat(jdbc.queryForObject("select status from society_member where id = ?", String.class, in.member().getId())).isEqualTo("INVITED");
    }

    @Test
    void badInputIsRefusedOnTheFieldAndNothingChanges() throws Exception {
        LoggedIn in = invited(Set.of(Role.OWNER));
        long v = in.member().getVersion();
        activate(in, "{\"name\":\"A\",\"language\":\"en\",\"version\":" + v + "}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("name"));
        activate(in, "{\"name\":\" A \",\"language\":\"en\",\"version\":" + v + "}").andExpect(status().isBadRequest());
        activate(in, "{\"name\":\"Asha\",\"language\":\"fr\",\"version\":" + v + "}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("language"));
        activate(in, "{\"name\":\"Asha\",\"language\":\"en\"}").andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("select status from society_member where id = ?", String.class, in.member().getId())).isEqualTo("INVITED");
    }

    @Test
    void fieldsOfTheRequestThatAreNotPartOfTheStepAreIgnored() throws Exception {
        LoggedIn in = invited(Set.of(Role.OWNER));
        activate(in, "{\"name\":\"Asha Patil\",\"language\":\"en\",\"version\":" + in.member().getVersion()
                + ",\"roles\":[\"SOCIETY_ADMIN\"],\"flatLabel\":\"Z-9\",\"mobile\":\"+919000000000\",\"status\":\"DEACTIVATED\",\"societyId\":\"" + java.util.UUID.randomUUID() + "\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.roles[0]").value("OWNER")).andExpect(jsonPath("$.flatLabels[0]").value("A-101"))
                .andExpect(jsonPath("$.status").value("ACTIVE")).andExpect(jsonPath("$.mobile").value(in.person().getMobile().e164()));
    }

    @Test
    void aPersonOfAnotherSocietySeesOnlyTheirOwnSociety() throws Exception {
        LoggedIn a = login.active(Set.of(Role.OWNER));
        LoggedIn b = login.active(Set.of(Role.OWNER));
        mvc.perform(get("/api/v1/me").header("Authorization", a.bearer())).andExpect(jsonPath("$.society.id").value(a.society().getId().toString()));
        mvc.perform(get("/api/v1/me").header("Authorization", b.bearer())).andExpect(jsonPath("$.society.id").value(b.society().getId().toString()));
    }
}
