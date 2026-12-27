package com.hsp.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.AuthApi;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.RecordingLoginCodeSender;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notification.RecordingSender;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * F-025 design 7.2 "a code mixed up", AC-5.4, 11.4: a code works only for the number and the request it was made for, also when two people
 * share a mailbox, and a login code, a confirmation code and the two codes of an address change never open another door than their own.
 */
class CodeMixIT extends AbstractIntegrationTest {

    @Autowired AuthApi api;
    @Autowired TestLogin login;
    @Autowired MockMvc mvc;
    @Autowired RecordingLoginCodeSender sender;
    @Autowired @Qualifier("recordingEmailSender") RecordingSender mails;
    final JdbcTemplate owner = OwnerJdbc.template();

    private Member person(String address) {
        Member m = login.member(login.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        owner.update("update person set email = ? where id = ?", address, m.getPersonId());
        return m;
    }

    private void refused(String requestId, MobileNumber number, String code) throws Exception {
        api.loginWithId(requestId, number, code, "WEB", TestLogin.randomAddress()).andExpect(status().isBadRequest());
    }

    @Test
    void theCodesOfTwoPeopleWithOneMailboxAreNotMixedUp() throws Exception {
        String address = "family." + TestLogin.randomMobile().e164().substring(3) + "@example.in";
        Member asha = person(address);
        Member ravi = person(address);
        MobileNumber a = asha.getPerson().getMobile();
        MobileNumber r = ravi.getPerson().getMobile();
        api.requestCode(a, TestLogin.randomAddress()).andExpect(status().isAccepted());
        String codeA = sender.lastCodeTo(address).orElseThrow();
        String idA = api.lastRequestId(a);
        api.requestCode(r, TestLogin.randomAddress()).andExpect(status().isAccepted());
        String codeR = sender.lastCodeTo(address).orElseThrow();
        String idR = api.lastRequestId(r);
        assertThat(sender.mailsTo(address)).hasSize(2);

        if (!codeA.equals(codeR)) {
            refused(idR, r, codeA);
            refused(idA, a, codeR);
        }
        // the id of one request with the number of the other is no request at all
        api.loginWithId(idA, r, codeA, "WEB", TestLogin.randomAddress()).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("OTP_NOT_VALID"));
        String body = api.loginWithId(idR, r, codeR, "WEB", TestLogin.randomAddress()).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(body).contains(ravi.getPersonId().toString()).doesNotContain(asha.getPersonId().toString());
        assertThat(owner.queryForObject("select email_confirmed_at is null from person where id = ?", Boolean.class, asha.getPersonId()))
                .as("the login of one person confirms nothing for the other").isTrue();
    }

    @Test
    void aLoginCodeAndAConfirmationCodeDoNotOpenTheOtherDoor() throws Exception {
        LoggedIn in = login.active(Set.of(Role.OWNER));
        MobileNumber m = in.person().getMobile();
        api.requestCode(m, TestLogin.randomAddress()).andExpect(status().isAccepted());
        String loginCode = sender.lastCode(m).orElseThrow();
        mvc.perform(post("/api/v1/me/email-confirmation").header("Authorization", in.bearer())).andExpect(status().isAccepted());
        String confirmationCode = lastMailedCode();
        if (loginCode.equals(confirmationCode)) {
            return; // one time in a million both are the same six digits
        }
        mvc.perform(post("/api/v1/me/email-confirmation/verify").header("Authorization", in.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"" + loginCode + "\"}")).andExpect(status().isBadRequest());
        refused(api.lastRequestId(m), m, confirmationCode);
        assertThat(owner.queryForObject("select email_confirmed_at is null from person where id = ?", Boolean.class, in.person().getId())).isTrue();
    }

    private String lastMailedCode() {
        return Pattern.compile("(?<![0-9])[0-9]{6}(?![0-9])").matcher(mails.calls().getLast().body()).results().findFirst().orElseThrow().group();
    }

    private org.springframework.test.web.servlet.ResultActions call(LoggedIn in, String path, String body) throws Exception {
        return mvc.perform(post("/api/v1/me/" + path).header("Authorization", in.bearer()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    /** Slice D: all four codes of one person are open at the same time. Each is tried at every other door, then works at its own. */
    @Test
    void theCodesOfAnAddressChangeOpenNoOtherDoorAndNoOtherCodeOpensTheirs() throws Exception {
        LoggedIn in = login.active(Set.of(Role.OWNER));
        MobileNumber m = in.person().getMobile();
        String address = "mix." + m.e164().substring(3) + "@example.in";
        api.requestCode(m, TestLogin.randomAddress()).andExpect(status().isAccepted());
        String loginCode = sender.lastCode(m).orElseThrow();
        String requestId = api.lastRequestId(m);
        call(in, "email-confirmation", "").andExpect(status().isAccepted());
        String confirmation = lastMailedCode();
        call(in, "login-email/change", "").andExpect(status().isOk());
        String current = lastMailedCode();
        org.junit.jupiter.api.Assumptions.assumeTrue(Set.copyOf(java.util.List.of(loginCode, confirmation, current)).size() == 3, "equal by chance");

        for (String other : java.util.List.of(loginCode, confirmation)) {
            call(in, "login-email/change/current-code", "{\"code\":\"" + other + "\"}").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("EMAIL_CODE_WRONG"));
        }
        call(in, "login-email/change/current-code", "{\"code\":\"" + current + "\"}").andExpect(status().isOk());
        call(in, "login-email/change/new-address", "{\"email\":\"" + address + "\"}").andExpect(status().isOk());
        String fresh = lastMailedCode();
        org.junit.jupiter.api.Assumptions.assumeTrue(!Set.of(loginCode, confirmation, current).contains(fresh), "equal by chance");

        for (String other : java.util.List.of(loginCode, confirmation, current)) {
            call(in, "login-email/change/new-code", "{\"email\":\"" + address + "\",\"code\":\"" + other + "\"}").andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("EMAIL_CODE_WRONG"));
        }
        for (String other : java.util.List.of(loginCode, current, fresh)) {
            call(in, "email-confirmation/verify", "{\"code\":\"" + other + "\"}").andExpect(status().isBadRequest());
        }
        for (String other : java.util.List.of(confirmation, current, fresh)) {
            refused(requestId, m, other);
        }
        assertThat(owner.queryForMap("select email, email_confirmed_at from person where id = ?", in.person().getId()))
                .containsEntry("email", com.hsp.common.testsupport.TestPeople.emailOf(m)).containsEntry("email_confirmed_at", null);
        call(in, "login-email/change/new-code", "{\"email\":\"" + address + "\",\"code\":\"" + fresh + "\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(address));
        refused(requestId, m, loginCode); // the change cancelled it (AC-8.6)
    }
}
