package com.hsp.people;

import com.hsp.common.testsupport.OwnerJdbc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** T-15: AC-7.2, 7.4, 7.5, 6.7 for PUT /me. */
class ProfileUpdateIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    JdbcTemplate jdbc = OwnerJdbc.template();

    private ResultActions update(LoggedIn in, String body) throws Exception {
        return mvc.perform(put("/api/v1/me").header("Authorization", in.bearer()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private long version(LoggedIn in) {
        return jdbc.queryForObject("select version from society_member where id = ?", Long.class, in.member().getId());
    }

    @Test
    void iChangeMyNameEmailAndLanguageAndSeeThemAtOnce() throws Exception {
        LoggedIn in = login.active(Set.of(Role.OWNER));
        long v = version(in);
        update(in, "{\"name\":\"  Asha Patil \",\"email\":\"asha@example.com\",\"language\":\"hi\",\"version\":" + v + "}").andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Asha Patil")).andExpect(jsonPath("$.email").value("asha@example.com"))
                .andExpect(jsonPath("$.language").value("hi")).andExpect(jsonPath("$.version").value(v + 1));
        mvc.perform(get("/api/v1/me").header("Authorization", in.bearer())).andExpect(jsonPath("$.name").value("Asha Patil"))
                .andExpect(jsonPath("$.language").value("hi")).andExpect(jsonPath("$.version").value(v + 1));
        // F-025 BR-10: it cannot be removed (F-002 AC-7.2 could); a request without the field leaves it as it is
        for (String blank : new String[] {"", "   "}) {
            update(in, "{\"name\":\"Asha Patil\",\"email\":\"" + blank + "\",\"language\":\"hi\",\"version\":" + (v + 1) + "}").andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors[0].field").value("email"));
        }
        update(in, "{\"name\":\"Asha Patil\",\"language\":\"hi\",\"version\":" + (v + 1) + "}").andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("asha@example.com"));
        assertThat(jdbc.queryForObject("select email from person where id = ?", String.class, in.person().getId())).isEqualTo("asha@example.com");
        assertThat(jdbc.queryForObject("select count(*) from audit_log where action = 'PERSON_CHANGED' and target_id = ?", Integer.class, in.member().getId())).isEqualTo(2);
    }

    @Test
    void numberRolesFlatLabelStatusAndSocietyDoNotChangeEvenWhenSent() throws Exception {
        LoggedIn in = login.active(Set.of(Role.OWNER));
        update(in, "{\"name\":\"Asha Patil\",\"language\":\"en\",\"version\":" + version(in) + ",\"mobile\":\"+919000000001\",\"roles\":[\"SOCIETY_ADMIN\"],"
                + "\"flatLabel\":\"Z-9\",\"status\":\"DEACTIVATED\",\"societyId\":\"" + UUID.randomUUID() + "\",\"id\":\"" + UUID.randomUUID() + "\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.mobile").value(in.person().getMobile().e164()))
                .andExpect(jsonPath("$.roles[0]").value("OWNER")).andExpect(jsonPath("$.flatLabels[0]").value("A-101"))
                .andExpect(jsonPath("$.status").value("ACTIVE")).andExpect(jsonPath("$.society.id").value(in.society().getId().toString()));
        assertThat(jdbc.queryForObject("select mobile from person where id = ?", String.class, in.person().getId())).isEqualTo(in.person().getMobile().e164());
    }

    @Test
    void anEmptyNameOrABadEmailIsRefusedOnTheFieldAndNothingIsSaved() throws Exception {
        LoggedIn in = login.active(Set.of(Role.OWNER));
        long v = version(in);
        update(in, "{\"name\":\"\",\"language\":\"en\",\"version\":" + v + "}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("name"));
        update(in, "{\"name\":\" A \",\"language\":\"en\",\"version\":" + v + "}").andExpect(status().isBadRequest());
        update(in, "{\"name\":\"Asha\",\"email\":\"not-an-email\",\"language\":\"en\",\"version\":" + v + "}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("email"));
        update(in, "{\"name\":\"Asha\",\"language\":\"fr\",\"version\":" + v + "}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("language"));
        update(in, "{\"name\":\"Asha\",\"language\":\"en\"}").andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("select name from person where id = ?", String.class, in.person().getId())).isEqualTo("Test Person");
        assertThat(version(in)).isEqualTo(v);
    }

    @Test
    void aSaveWithAnOldVersionIsRefused() throws Exception {
        LoggedIn in = login.active(Set.of(Role.OWNER));
        long v = version(in);
        update(in, "{\"name\":\"First Change\",\"language\":\"en\",\"version\":" + v + "}").andExpect(status().isOk());
        update(in, "{\"name\":\"Second Change\",\"language\":\"en\",\"version\":" + v + "}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
        assertThat(jdbc.queryForObject("select name from person where id = ?", String.class, in.person().getId())).isEqualTo("First Change");
    }

    @Test
    void thereIsNoWayToChangeSomeoneElsesProfileAndALoginIsNeeded() throws Exception {
        LoggedIn me = login.active(Set.of(Role.OWNER));
        LoggedIn other = login.active(Set.of(Role.OWNER));
        mvc.perform(put("/api/v1/me").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Asha\",\"language\":\"en\",\"version\":0}"))
                .andExpect(status().isUnauthorized());
        update(me, "{\"name\":\"Mine Only\",\"language\":\"en\",\"version\":" + version(me) + ",\"personId\":\"" + other.person().getId() + "\",\"memberId\":\""
                + other.member().getId() + "\"}").andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select name from person where id = ?", String.class, other.person().getId())).isEqualTo("Test Person");
        assertThat(jdbc.queryForObject("select name from person where id = ?", String.class, me.person().getId())).isEqualTo("Mine Only");
        mvc.perform(put("/api/v1/me/" + other.member().getId()).header("Authorization", me.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{}")).andExpect(status().isNotFound());
    }
}
