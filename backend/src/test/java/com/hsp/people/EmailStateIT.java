package com.hsp.people;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.contact.EmailAddress;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.people.entity.EmailState;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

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
        // B-098: a text that is no usable address cannot get a code either
        Member broken = member(admin, "Broken One", Role.OWNER, MemberStatus.ACTIVE);
        jdbc.update("update person set email = 'asha at example.in' where id = ?", broken.getPersonId());
        read(admin, "/email-summary").andExpect(jsonPath("$.cannotLogIn").value(3));
        read(admin, "?emailState=MISSING&search=Broken").andExpect(jsonPath("$.items.length()").value(1)).andExpect(jsonPath("$.items[0].emailState").value("MISSING"));
        read(admin, "?emailState=NOT_CONFIRMED&search=Broken").andExpect(jsonPath("$.items.length()").value(0));
        // AC-B098.3: the Society Admin corrects it, one less
        mvc.perform(put("/api/v1/people/" + broken.getId() + "/login-email").header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"asha.fixed@example.in\",\"version\":" + broken.getVersion() + ",\"confirmed\":true}")).andExpect(status().isOk());
        read(admin, "/email-summary").andExpect(jsonPath("$.cannotLogIn").value(2));
        // a resident reads nobody, also not himself, on this path
        LoggedIn owner = login.login(login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE), "WEB");
        read(owner, "/email-summary").andExpect(status().isForbidden());
        read(other, "/" + active.getId()).andExpect(status().isNotFound());
    }

    /** AC-B098.2: the database and Java give the same answer for every example of the shared file, confirmed or not: the count, the filter and the state. */
    @Test
    void theCountTheFilterAndTheStateAgree() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        Member probe = member(admin, "Probe Person", Role.OWNER, MemberStatus.ACTIVE);
        JsonNode examples = JsonMapper.builder().build().readTree(Files.readString(Path.of("../packages/shared/test-fixtures/email-addresses.json")));
        List<String> inputs = new ArrayList<>();
        examples.get("valid").forEach(n -> inputs.add(n.get("input").asString()));
        examples.get("invalid").forEach(n -> inputs.add(n.asString()));
        int checked = 0;
        for (String input : inputs) {
            if (input.isBlank() || input.length() > 254 || input.indexOf('\0') >= 0) {
                continue; // the column holds none of these
            }
            for (boolean confirmed : new boolean[] {false, true}) {
                jdbc.update("update person set email = ?, email_confirmed_at = case when ? then now() end where id = ?", input, confirmed, probe.getPersonId());
                EmailState expected = EmailAddress.parse(input).isEmpty() ? EmailState.MISSING : confirmed ? EmailState.CONFIRMED : EmailState.NOT_CONFIRMED;
                read(admin, "/email-summary").andExpect(jsonPath("$.cannotLogIn").value(expected == EmailState.MISSING ? 1 : 0));
                for (EmailState filter : EmailState.values()) {
                    read(admin, "?search=Probe&emailState=" + filter).andExpect(jsonPath("$.items.length()").value(filter == expected ? 1 : 0));
                }
                read(admin, "?search=Probe").andExpect(jsonPath("$.items[0].emailState").value(expected.name()));
            }
            checked++;
        }
        assertThat(checked).isGreaterThan(20);
    }
}
