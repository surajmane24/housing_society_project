package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notification.device.DeviceRegistrationService;
import com.hsp.people.entity.Member;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * US-7 N11, N12 (design 5.7, D-18, T-C1): the phone registers in its own session; the registration goes with logout, log out
 * everywhere, deactivation, another person on the same phone, the same token in another society; at most 10 per person; the token
 * is never in an answer or a log.
 */
@ExtendWith(OutputCaptureExtension.class)
class DeviceRegistrationIT extends AbstractIntegrationTest {

    @Autowired TestLogin login;
    @Autowired MockMvc mvc;
    @Autowired MutableClock clock;
    @Autowired DeviceTokens tokens;
    final JdbcTemplate owner = OwnerJdbc.template();

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    static String token() {
        return "fcm-" + UUID.randomUUID() + ":APA91b" + UUID.randomUUID().toString().replace("-", "");
    }

    private ResultActions register(LoggedIn who, UUID installation, String platform, String token, String language) throws Exception {
        return mvc.perform(put("/api/v1/me/devices/" + installation).header("Authorization", who.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"platform\":\"" + platform + "\",\"pushToken\":\"" + token + "\",\"appLanguage\":\"" + language + "\"}"));
    }

    private ResultActions register(LoggedIn who, UUID installation, String token) throws Exception {
        return register(who, installation, "ANDROID", token, "en");
    }

    private LoggedIn phone(Member m) {
        return login.login(m, "MOBILE");
    }

    private List<Map<String, Object>> rowsOf(Member m) {
        return owner.queryForList("select id, society_id, member_id, session_id, installation_id, platform, provider, push_token, push_token_cipher, push_token_key, push_token_hash, "
                + "app_language, created_at, last_seen_at from device_registration where member_id = ? order by created_at", m.getId());
    }

    private List<Map<String, Object>> rowsWithToken(String token) {
        return owner.queryForList("select member_id, society_id from device_registration where push_token_hash = ?", tokens.hash(token));
    }

    /** AC-7.1: a phone-app session registers its phone; the same installation again refreshes the one row. */
    @Test
    void registers(CapturedOutput output) throws Exception {
        LoggedIn web = login.active(Set.of(Role.OWNER));
        LoggedIn phone = phone(web.member());
        UUID installation = UUID.randomUUID();
        String token = token();
        String answer = register(phone, installation, "ANDROID", token, "mr").andExpect(status().isNoContent()).andReturn().getResponse()
                .getContentAsString();
        assertThat(answer).isEmpty();

        List<Map<String, Object>> rows = rowsOf(web.member());
        assertThat(rows).singleElement().satisfies(r -> {
            assertThat(r).containsEntry("society_id", web.society().getId()).containsEntry("session_id", phone.sessionId())
                    .containsEntry("installation_id", installation).containsEntry("platform", "ANDROID").containsEntry("provider", "FCM")
                    .containsEntry("push_token", null).containsEntry("app_language", "mr");
            assertThat(tokens.read(r)).isEqualTo(token);
            assertThat((String) r.get("push_token_hash")).matches("[0-9a-f]{64}").doesNotContain(token);
        });
        clock.advance(Duration.ofMinutes(5));
        String refreshed = token();
        register(phone, installation, "ANDROID", refreshed, "hi").andExpect(status().isNoContent());
        assertThat(rowsOf(web.member())).singleElement().satisfies(r -> {
            assertThat(r).containsEntry("push_token", null).containsEntry("app_language", "hi");
            assertThat(tokens.read(r)).isEqualTo(refreshed);
            assertThat(r.get("last_seen_at")).isNotEqualTo(rows.get(0).get("last_seen_at"));
            assertThat(r.get("created_at")).isEqualTo(rows.get(0).get("created_at"));
        });
        assertThat(output.getAll()).as("trap 9: the token is never logged").doesNotContain(token).doesNotContain(refreshed)
                .contains("Phone registered: member " + web.member().getId());
    }

    /** N11 "mobile session only": a web session is refused (403), nothing is stored. */
    @Test
    void aWebSessionCannotRegister() throws Exception {
        LoggedIn web = login.active(Set.of(Role.TENANT));
        register(web, UUID.randomUUID(), token()).andExpect(status().isForbidden());
        assertThat(rowsOf(web.member())).isEmpty();
        mvc.perform(put("/api/v1/me/devices/" + UUID.randomUUID()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"platform\":\"ANDROID\",\"pushToken\":\"" + token() + "\",\"appLanguage\":\"en\"}")).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/v1/me/devices/" + UUID.randomUUID())).andExpect(status().isUnauthorized());
    }

    /** Design 3.3: token 16 to 512 of [A-Za-z0-9:_-.], platform ANDROID or IOS, language en/hi/mr; the refused token is not echoed. */
    @Test
    void badInputIsRefusedWithoutEchoingTheToken() throws Exception {
        LoggedIn phone = phone(login.active(Set.of(Role.OWNER)).member());
        UUID installation = UUID.randomUUID();
        String hostile = "<script>alert(1)</script>-token-0123456789";
        for (String[] bad : new String[][] {
                {"ANDROID", "short-token", "en"}, {"ANDROID", "a".repeat(513), "en"}, {"ANDROID", hostile, "en"},
                {"ANDROID", "token with spaces 0123456789", "en"}, {"ANDROID", "token\\u0000nul-0123456789", "en"},
                {"WINDOWS", token(), "en"}, {"ANDROID", token(), "de"}, {"ANDROID", token(), ""}, {"ANDROID", "", "en"}}) {
            String body = register(phone, installation, bad[0], bad[1], bad[2]).andExpect(status().isBadRequest()).andReturn().getResponse()
                    .getContentAsString();
            if (bad[1].length() > 0) {
                assertThat(body).as("the refused token is not echoed").doesNotContain(bad[1]);
            }
        }
        mvc.perform(put("/api/v1/me/devices/not-a-uuid").header("Authorization", phone.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"platform\":\"ANDROID\",\"pushToken\":\"" + token() + "\",\"appLanguage\":\"en\"}")).andExpect(status().isBadRequest());
        assertThat(rowsOf(phone.member())).isEmpty();
        // a 512-character token of every allowed character is accepted (FCM and hex APNs tokens)
        String longest = ("Aa0:_-." + "x".repeat(505));
        register(phone, installation, "IOS", longest, "en").andExpect(status().isNoContent());
        assertThat(rowsOf(phone.member())).singleElement().satisfies(r -> assertThat(r).containsEntry("provider", "APNS"));
    }

    /** AC-7.4: logout removes the registration of that session at once; the other phone stays until "log out everywhere". */
    @Test
    void logoutAndLogoutEverywhereRemoveRegistrations() throws Exception {
        Member m = login.active(Set.of(Role.OWNER)).member();
        LoggedIn first = phone(m);
        LoggedIn second = phone(m);
        LoggedIn third = phone(m);
        register(first, UUID.randomUUID(), token()).andExpect(status().isNoContent());
        register(second, UUID.randomUUID(), token()).andExpect(status().isNoContent());
        register(third, UUID.randomUUID(), token()).andExpect(status().isNoContent());
        assertThat(rowsOf(m)).hasSize(3);

        mvc.perform(post("/api/v1/auth/logout").header("Authorization", first.bearer())).andExpect(status().isNoContent());
        assertThat(rowsOf(m)).extracting(r -> r.get("session_id")).containsExactlyInAnyOrder(second.sessionId(), third.sessionId());

        mvc.perform(post("/api/v1/auth/logout-all").header("Authorization", second.bearer())).andExpect(status().isNoContent());
        assertThat(rowsOf(m)).isEmpty();
    }

    /** AC-7.4: deactivation ends the sessions (AccessEnded) and with them the registrations. */
    @Test
    void deactivationRemovesRegistrations() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        Member m = login.member(admin.society(), TestLogin.randomMobile(), "Dev Deactivated", Set.of(Role.TENANT),
                com.hsp.people.entity.MemberStatus.ACTIVE);
        register(phone(m), UUID.randomUUID(), token()).andExpect(status().isNoContent());
        assertThat(rowsOf(m)).hasSize(1);
        long version = owner.queryForObject("select version from society_member where id = ?", Long.class, m.getId());
        mvc.perform(post("/api/v1/people/" + m.getId() + "/deactivate").header("Authorization", admin.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"version\":" + version + "}")).andExpect(status().isOk());
        assertThat(rowsOf(m)).isEmpty();
    }

    /** E-8, AC-7.4: another person logs in on the same phone (same installation, or the same token after a reinstall): only he gets pushes. */
    @Test
    void anotherPersonOnTheSamePhoneTakesItOver() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        Member asha = login.member(admin.society(), TestLogin.randomMobile(), "Asha", Set.of(Role.OWNER), com.hsp.people.entity.MemberStatus.ACTIVE);
        Member ravi = login.member(admin.society(), TestLogin.randomMobile(), "Ravi", Set.of(Role.OWNER), com.hsp.people.entity.MemberStatus.ACTIVE);
        UUID installation = UUID.randomUUID();
        String token = token();
        register(phone(asha), installation, token).andExpect(status().isNoContent());
        register(phone(ravi), installation, token).andExpect(status().isNoContent());
        assertThat(rowsOf(asha)).isEmpty();
        assertThat(rowsOf(ravi)).hasSize(1);

        // app data cleared: a new installation id with the same token
        UUID reinstalled = UUID.randomUUID();
        register(phone(asha), reinstalled, token).andExpect(status().isNoContent());
        assertThat(rowsOf(ravi)).isEmpty();
        assertThat(rowsWithToken(token)).singleElement().satisfies(r -> assertThat(r).containsEntry("member_id", asha.getId()));
    }

    /** R-12, E-8: the same phone logs in to another society: its token is released in the first society. */
    @Test
    void theSameTokenInAnotherSocietyIsReleasedThere() throws Exception {
        Member a = login.active(Set.of(Role.OWNER)).member();
        Member b = login.active(Set.of(Role.TENANT)).member();
        assertThat(a.getSocietyId()).isNotEqualTo(b.getSocietyId());
        String token = token();
        register(phone(a), UUID.randomUUID(), token).andExpect(status().isNoContent());
        Member other = login.active(Set.of(Role.OWNER)).member();
        register(phone(other), UUID.randomUUID(), token()).andExpect(status().isNoContent());
        register(phone(b), UUID.randomUUID(), token).andExpect(status().isNoContent());
        assertThat(rowsWithToken(token)).singleElement().satisfies(r -> assertThat(r).containsEntry("society_id", b.getSocietyId()));
        assertThat(rowsOf(other)).as("other tokens of other societies stay").hasSize(1);
    }

    /** N12: the phone removes its own registration before logging out; another person's installation id changes nothing. */
    @Test
    void unregisterOwnOnly() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        Member asha = login.member(admin.society(), TestLogin.randomMobile(), "Asha", Set.of(Role.OWNER), com.hsp.people.entity.MemberStatus.ACTIVE);
        Member ravi = login.member(admin.society(), TestLogin.randomMobile(), "Ravi", Set.of(Role.FAMILY_MEMBER),
                com.hsp.people.entity.MemberStatus.ACTIVE);
        UUID ashaPhone = UUID.randomUUID();
        LoggedIn asPhone = phone(asha);
        register(asPhone, ashaPhone, token()).andExpect(status().isNoContent());
        LoggedIn raviWeb = login.login(ravi, "WEB");
        mvc.perform(delete("/api/v1/me/devices/" + ashaPhone).header("Authorization", raviWeb.bearer())).andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/me/devices/" + ashaPhone).header("Authorization", admin.bearer())).andExpect(status().isNoContent());
        assertThat(rowsOf(asha)).hasSize(1);
        mvc.perform(delete("/api/v1/me/devices/" + ashaPhone).header("Authorization", asPhone.bearer())).andExpect(status().isNoContent());
        assertThat(rowsOf(asha)).isEmpty();
        mvc.perform(delete("/api/v1/me/devices/" + ashaPhone).header("Authorization", asPhone.bearer())).andExpect(status().isNoContent());
    }

    /** AC-18.1, design 7.1: every one of the six roles may register its own phone (N11 needs a phone session, so not in the matrix). */
    @Test
    void everyRoleMayRegisterItsPhoneAnInvitedPersonMayNot() throws Exception {
        for (Role role : Role.values()) {
            Member m = login.active(Set.of(role)).member();
            register(phone(m), UUID.randomUUID(), token()).andExpect(status().isNoContent());
            assertThat(rowsOf(m)).as(role.name()).hasSize(1);
        }
        var society = login.society();
        Member invited = login.member(society, Set.of(Role.SOCIETY_ADMIN), com.hsp.people.entity.MemberStatus.INVITED);
        register(phone(invited), UUID.randomUUID(), token()).andExpect(status().isForbidden());
        assertThat(rowsOf(invited)).isEmpty();
    }

    /** AC-18.2: as the application role a society sees and deletes only its own phones; unbound sees none. */
    @Test
    void rowsAreIsolatedBySociety(@Autowired JdbcTemplate appJdbc, @Autowired org.springframework.transaction.support.TransactionTemplate tx)
            throws Exception {
        Member a = login.active(Set.of(Role.OWNER)).member();
        Member b = login.active(Set.of(Role.OWNER)).member();
        register(phone(a), UUID.randomUUID(), token()).andExpect(status().isNoContent());
        register(phone(b), UUID.randomUUID(), token()).andExpect(status().isNoContent());
        UUID societyA = a.getSocietyId();
        UUID societyB = b.getSocietyId();
        long seen = com.hsp.common.tenancy.SocietyContext.runAs(societyA, () -> tx.execute(s -> appJdbc.queryForObject(
                "select count(*) from device_registration where society_id = ?", Long.class, societyB)));
        long own = com.hsp.common.tenancy.SocietyContext.runAs(societyA, () -> tx.execute(s -> appJdbc.queryForObject(
                "select count(*) from device_registration where society_id = ?", Long.class, societyA)));
        int deleted = com.hsp.common.tenancy.SocietyContext.runAs(societyA, () -> tx.execute(s -> appJdbc.update(
                "delete from device_registration where member_id = ?", b.getId())));
        assertThat(seen).isZero();
        assertThat(own).isEqualTo(1);
        assertThat(deleted).isZero();
        assertThat(tx.<Long>execute(s -> appJdbc.queryForObject("select count(*) from device_registration", Long.class))).isZero();
        assertThat(rowsOf(b)).hasSize(1);
    }

    /** AC-7.7: the 11th phone removes the oldest registration. */
    @Test
    void eleventhRemovesOldest() throws Exception {
        Member m = login.active(Set.of(Role.OWNER)).member();
        UUID first = null;
        for (int i = 0; i < DeviceRegistrationService.MAX_PER_MEMBER + 1; i++) {
            UUID installation = UUID.randomUUID();
            if (i == 0) {
                first = installation;
            }
            register(phone(m), installation, token()).andExpect(status().isNoContent());
            clock.advance(Duration.ofSeconds(1));
        }
        List<Map<String, Object>> rows = rowsOf(m);
        assertThat(rows).hasSize(10);
        assertThat(rows).extracting(r -> r.get("installation_id")).doesNotContain(first);
    }
}
