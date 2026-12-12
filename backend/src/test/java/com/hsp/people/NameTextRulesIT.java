package com.hsp.people;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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

/** O-S1 (AC-1.10): every name field of F-002 refuses control and format characters with a field error, never a 409 or 500. */
class NameTextRulesIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired JdbcTemplate jdbc;

    // JSON escapes: the body carries the character as \\uXXXX, so the server sees the real character
    private static final String[] BAD_NAMES = {"Asha\\u200bPatil", "Asha\\u0000Patil", "Asha\\tPatil", "Asha\\u202ePatil", "\\u200dAsha", "=cmd|Asha"};

    @Test
    void inviteRefusesHiddenCharactersInTheNameAndTheFlatLabel() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        for (String bad : BAD_NAMES) {
            mvc.perform(post("/api/v1/people").header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":\"" + bad + "\",\"mobile\":\"" + TestLogin.randomMobile().e164() + "\",\"roles\":[\"COMMITTEE_MEMBER\"]}"))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.fieldErrors[0].field").value("name")).andExpect(jsonPath("$.fieldErrors[0].messageKey").value("validation.text"));
        }
        mvc.perform(post("/api/v1/people").header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Asha Patil\",\"mobile\":\"" + TestLogin.randomMobile().e164() + "\",\"roles\":[\"OWNER\"],\"flatLabel\":\"A\\u200b-1\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("flatLabel"));
    }

    @Test
    void inviteAcceptsOrdinaryDevanagariWithItsJoiners() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        mvc.perform(post("/api/v1/people").header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"आशा क्‍ष\",\"mobile\":\"" + TestLogin.randomMobile().e164() + "\",\"roles\":[\"COMMITTEE_MEMBER\"]}"))
                .andExpect(status().isCreated());
    }

    @Test
    void editOfAPersonRefusesHiddenCharacters() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        var target = login.member(admin.society(), Set.of(Role.COMMITTEE_MEMBER), MemberStatus.ACTIVE);
        long version = jdbc.queryForObject("select version from society_member where id = ?", Long.class, target.getId());
        for (String bad : BAD_NAMES) {
            mvc.perform(put("/api/v1/people/" + target.getId()).header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":\"" + bad + "\",\"roles\":[\"COMMITTEE_MEMBER\"],\"version\":" + version + "}"))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].messageKey").value("validation.text"));
        }
    }

    @Test
    void myOwnProfileAndTheWelcomeStepRefuseHiddenCharacters() throws Exception {
        LoggedIn active = login.active(Set.of(Role.OWNER));
        mvc.perform(put("/api/v1/me").header("Authorization", active.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Asha\\u200bPatil\",\"language\":\"en\",\"version\":" + active.member().getVersion() + "}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].messageKey").value("validation.text"));
        var society = login.society();
        LoggedIn invited = login.login(login.member(society, Set.of(Role.OWNER), MemberStatus.INVITED), "WEB");
        mvc.perform(post("/api/v1/me/activation").header("Authorization", invited.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Asha\\u200bPatil\",\"language\":\"en\",\"version\":" + invited.member().getVersion() + "}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].messageKey").value("validation.text"));
    }
}
