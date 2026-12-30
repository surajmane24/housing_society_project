package com.hsp.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AuthApi.Device;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.jayway.jsonpath.JsonPath;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** F-025, written by the security tester. Nothing from before a change is worth anything afterwards. */
class LoginEmailSecurityTesterIT extends AccountTestBase {

    private int ask(MobileNumber mobile, String address) throws Exception {
        return auth.requestCode(mobile.e164(), address, Device.UNKNOWN).andReturn().getResponse().getStatus();
    }

    private ResultActions invite(LoggedIn admin, String mobile, String address) throws Exception {
        return mvc.perform(post("/api/v1/people").header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"New Person\",\"mobile\":\"" + mobile + "\",\"email\":\"" + address + "\",\"roles\":[\"TREASURER\"]}"));
    }

    /** An invite is cancelled and made again with another mailbox: neither the code nor the session from before is worth anything. */
    @Test
    void aCancelledAndRepeatedInviteKeepsNothingOfTheOldMailbox() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        MobileNumber mobile = TestLogin.randomMobile();
        Member first = login.member(admin.society(), mobile, "First Invite", Set.of(Role.COMMITTEE_MEMBER), MemberStatus.INVITED);
        LoggedIn old = login.login(first, "WEB");
        assertThat(ask(mobile, TestLogin.randomAddress())).isEqualTo(202);
        String code = loginCodes.lastCodeTo(com.hsp.common.testsupport.TestPeople.emailOf(mobile)).orElseThrow();
        mvc.perform(post("/api/v1/people/" + first.getId() + "/invite/cancel").header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":" + first.getVersion() + "}")).andExpect(status().is2xxSuccessful());
        invite(admin, mobile.e164(), fresh("again")).andExpect(status().isCreated());
        refused(auth.login(mobile, code, "WEB"), 400, "OTP_NOT_VALID");
        me(old).andExpect(status().isUnauthorized());
    }

    /** One code, eight logins at the same moment: one session. */
    @Test
    void aCodeOpensOneSessionAlsoAtTheSameMoment() throws Exception {
        LoggedIn me = login.active(Set.of(Role.OWNER));
        MobileNumber mobile = me.person().getMobile();
        assertThat(ask(mobile, TestLogin.randomAddress())).isEqualTo(202);
        String code = loginCodes.lastCodeTo(addressOf(me)).orElseThrow();
        try (ExecutorService pool = Executors.newFixedThreadPool(8)) {
            Callable<Integer> one = () -> auth.login(mobile, code, "WEB").andReturn().getResponse().getStatus();
            int ok = 0;
            for (var f : pool.invokeAll(java.util.Collections.nCopies(8, one))) {
                ok += f.get() == 200 ? 1 : 0;
            }
            assertThat(ok).isEqualTo(1);
        }
    }

    /** After a change by the Society Admin the renewal token of the person is worth nothing. */
    @Test
    void theRenewalTokenEndsWithTheChange() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn person = login.active(admin.society(), Set.of(Role.OWNER));
        assertThat(ask(person.person().getMobile(), TestLogin.randomAddress())).isEqualTo(202);
        String token = JsonPath.read(auth.login(person.person().getMobile(), loginCodes.lastCodeTo(addressOf(person)).orElseThrow(), "MOBILE")
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.refreshToken");
        adminSets(admin, person, fresh("new")).andExpect(status().isOk());
        auth.refreshWithBody(token).andExpect(status().isUnauthorized());
    }
}
