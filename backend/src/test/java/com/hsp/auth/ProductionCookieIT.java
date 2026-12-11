package com.hsp.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.AuthApi;
import com.hsp.common.testsupport.ProductionLikeConfig;
import com.hsp.common.testsupport.RecordingLoginCodeSender;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.people.entity.MemberStatus;
import com.jayway.jsonpath.JsonPath;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** Security Tester, F-002: the renewal cookie as the production profile sends it (AC-2.8, ADR-006 section 5). */
@ProductionLikeConfig
class ProductionCookieIT extends AbstractIntegrationTest {

    @Autowired AuthApi api;
    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired RecordingLoginCodeSender sender;

    @Test
    void theCookieIsSecureHttpOnlyStrictAndHostOnlyOnLoginRenewalAndLogout() throws Exception {
        MobileNumber m = TestLogin.randomMobile();
        login.member(login.society(), m, "Asha Test", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        api.requestCode(m, TestLogin.randomAddress()).andExpect(status().isAccepted());

        String issued = cookie(api.login(m, waitForCode(m), "WEB").andExpect(status().isOk()).andReturn());
        String token = issued.substring("hsp_refresh=".length(), issued.indexOf(';'));
        // only the https origin of this environment may renew
        api.refreshWithCookie(token, "http://app.example").andExpect(status().isForbidden());
        api.refreshWithCookie(token, "http://localhost:3000").andExpect(status().isForbidden());
        MvcResult renewed = api.refreshWithCookie(token, "https://app.example").andExpect(status().isOk()).andReturn();
        String access = JsonPath.read(renewed.getResponse().getContentAsString(), "$.accessToken");
        MvcResult out = mvc.perform(post("/api/v1/auth/logout").header("Authorization", "Bearer " + access))
                .andExpect(status().isNoContent()).andReturn();

        for (String header : new String[] {issued, cookie(renewed), cookie(out)}) {
            assertThat(header).contains("; Secure").contains("; HttpOnly").contains("; SameSite=Strict")
                    .contains("; Path=/api/v1/auth").doesNotContain("Domain=");
        }
        assertThat(cookie(out)).contains("Max-Age=0");
    }

    /** The production profile sends the code on another thread, after the answer. */
    private String waitForCode(MobileNumber m) throws InterruptedException {
        for (int i = 0; i < 100 && sender.count(m) == 0; i++) {
            Thread.sleep(50);
        }
        return sender.lastCode(m).orElseThrow();
    }

    private static String cookie(MvcResult r) {
        String header = r.getResponse().getHeader("Set-Cookie");
        assertThat(header).startsWith("hsp_refresh=");
        return header;
    }
}
