package com.hsp.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.account.service.PersonLoginEmailService;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

/** F-025 AC-12.3: a known device is forgotten when somebody else changes the number or the address, or the person is deactivated; not by his own change. */
class KnownDeviceForgottenIT extends AccountTestBase {

    @Autowired PersonLoginEmailService byOperator;

    private LoggedIn admin;
    private LoggedIn person;

    @BeforeEach
    void aPersonWithAKnownPhone() throws Exception {
        admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        person = login.active(admin.society(), Set.of(Role.OWNER));
        auth.requestCode(person.person().getMobile(), TestLogin.randomAddress()).andExpect(status().isAccepted());
        String body = auth.login(person.person().getMobile(), loginCodes.lastCodeTo(addressOf(person)).orElseThrow(), "MOBILE").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<String>read(body, "$.deviceMark")).isNotBlank();
        assertThat(devices()).isEqualTo(1);
    }

    private int devices() {
        return owner.queryForObject("select count(*) from known_device where person_id = ?", Integer.class, person.person().getId());
    }

    @Test
    void afterAChangeOfTheAddressByTheSocietyAdmin() throws Exception {
        adminSets(admin, person, fresh("new")).andExpect(status().isOk());
        assertThat(devices()).isZero();
    }

    @Test
    void afterAChangeOfTheAddressByTheOperator() {
        SocietyContext.runAs(person.society().getId(), () -> byOperator.changeByOperator(person.person().getMobile(), EmailAddress.of(fresh("operator"))));
        assertThat(devices()).isZero();
    }

    @Test
    void afterAChangeOfTheNumber() throws Exception {
        mvc.perform(put("/api/v1/people/" + person.member().getId() + "/mobile").header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"mobile\":\"" + TestLogin.randomMobile().e164() + "\",\"version\":" + version(person) + "}")).andExpect(status().isOk());
        assertThat(devices()).isZero();
    }

    @Test
    void afterADeactivation() throws Exception {
        mvc.perform(post("/api/v1/people/" + person.member().getId() + "/deactivate").header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":" + version(person) + "}")).andExpect(status().isOk());
        assertThat(devices()).isZero();
    }

    /** His own change proved both mailboxes: the device stays known. A refused change by the admin forgets nothing either. */
    @Test
    void notAfterHisOwnChangeAndNotAfterARefusedOne() throws Exception {
        adminSets(admin, person, addressOf(admin)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("EMAIL_COMMITTEE_SHARED"));
        assertThat(devices()).isEqualTo(1);
        clock.advance(Duration.ofMinutes(2));
        String mine = fresh("mine");
        LoggedIn now = sameSession(person);
        finish(now, mine, upToTheNewCode(now, mine)).andExpect(status().isOk());
        assertThat(devices()).isEqualTo(1);
    }
}
