package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Value;
import com.hsp.people.entity.Member;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Security tester, slices B to D (05-security-report.md, "Slices B to D"): the notification log for every role and another society,
 * the registered phone (token hash, hostile tokens, extra body fields, ended session, takeover), the person's own switches and the
 * society settings with extra fields (mass assignment), the test message limit through a second session and a second society, and the
 * keyed hashes of the e-mail confirmation (no unkeyed SHA-256 of any of the 10^6 codes matches).
 */
@PushTest
class NotificationSlicesBDSecurityTesterIT extends AbstractIntegrationTest {

    private static final String LOG = "/api/v1/notifications";

    @Autowired TestLogin login;
    @Autowired MockMvc mvc;
    @Autowired NotificationService notifications;
    @Autowired NotificationTestSupport nts;
    @Autowired TransactionTemplate tx;
    @Autowired MutableClock clock;
    @Autowired com.hsp.notification.delivery.RecordingPushSender push;
    @Autowired @Qualifier("recordingEmailSender") RecordingSender email;
    final JdbcTemplate owner = OwnerJdbc.template();

    @BeforeEach
    @AfterEach
    void clean() {
        push.reset();
        email.reset();
        clock.reset();
    }

    private void notice(UUID society, Member m, String key) {
        SocietyContext.runAs(society, () -> tx.execute(s -> notifications.request(NotificationRequest.of(NotificationTestTypes.NOTICE).key(key)
                .recipients(RecipientRule.persons(m.getId())).value("flat", Value.text("C-303")).value("amount", Value.omit())
                .value("when", Value.omit()).value("month", Value.omit()).value("note", Value.omit()).value("kind", Value.omit()).build())));
    }

    private ResultActions register(LoggedIn phone, UUID installation, String json) throws Exception {
        return mvc.perform(put("/api/v1/me/devices/" + installation).header("Authorization", phone.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private static String device(String token) {
        return "{\"platform\":\"ANDROID\",\"pushToken\":\"" + token + "\",\"appLanguage\":\"en\"}";
    }

    private static String freshToken(String prefix) {
        return prefix + UUID.randomUUID().toString().replace("-", "") + ":APA91bSec";
    }

    private static String sha256(String s) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
    }

    // ------------------------------------------------------------------ notification log (N15, N16)

    /** Six roles, no login and another society against the log list and a log row; the Treasurer gets 404 for a Category outside his two. */
    @Test
    void theLogIsForAdminAndTreasurerOnlyAndNeverAcrossSocieties() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member victim = w.person("Vera Victim", Role.OWNER);
        w.confirmedEmail(victim, "vera.victim@example.com");
        notice(w.society, victim, "sec-log-1");
        nts.process(w.society);
        UUID id = owner.queryForObject("select id from notification where recipient_member_id = ?", UUID.class, victim.getId());

        mvc.perform(get(LOG)).andExpect(status().isUnauthorized());
        mvc.perform(get(LOG + "/" + id)).andExpect(status().isUnauthorized());
        mvc.perform(get(LOG).header("Authorization", "Bearer garbage")).andExpect(status().isUnauthorized());
        for (Role role : List.of(Role.COMMITTEE_MEMBER, Role.OWNER, Role.TENANT, Role.FAMILY_MEMBER)) {
            LoggedIn who = w.as(w.person("Nobody " + role, role));
            w.api.get(who, LOG).andExpect(status().isForbidden());
            w.api.get(who, LOG + "/" + id).andExpect(status().isForbidden());
            w.api.get(who, LOG + "?search=Vera").andExpect(status().isForbidden());
        }
        // the person himself, a Treasurer (Category outside his two), another society's Society Admin
        w.api.get(w.as(victim), LOG + "/" + id).andExpect(status().isForbidden());
        LoggedIn treasurer = w.as(w.person("Tara Treasurer", Role.TREASURER));
        w.api.get(treasurer, LOG + "/" + id).andExpect(status().isNotFound());
        w.api.get(treasurer, LOG).andExpect(jsonPath("$.totalItems").value(0));
        NotificationWorld other = new NotificationWorld(login, mvc);
        w.api.get(other.admin, LOG + "/" + id).andExpect(status().isNotFound());
        w.api.get(other.admin, LOG + "?search=Vera").andExpect(jsonPath("$.totalItems").value(0));
        w.api.get(other.admin, LOG + "?flatId=" + w.flat("901")).andExpect(jsonPath("$.totalItems").value(0));
        // a guessed id and a bad id
        w.api.get(w.admin, LOG + "/" + UUID.randomUUID()).andExpect(status().isNotFound());
        w.api.get(w.admin, LOG + "/not-a-uuid").andExpect(status().isBadRequest());
        // the Admin of the right society sees it, with the masked address and without the full one, a token or the phone number
        String detail = w.api.get(w.admin, LOG + "/" + id).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(detail).doesNotContain("vera.victim@example.com").doesNotContain(victim.getPerson().getMobile().e164());
    }

    /** The search is a name search only: wildcards are text, address and phone number find nothing, hostile text is refused or empty. */
    @Test
    void logSearchTakesNoWildcardAndNoPhoneNumber() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Wanda Wild", Role.OWNER);
        notice(w.society, m, "sec-search-1");
        nts.process(w.society);
        for (String probe : List.of("%", "_", "%25", "W%", "%a%", "\\", "' or '1'='1", "a%27%20or%20%271%27=%271")) {
            ResultActions r = w.api.get(w.admin, LOG + "?search=" + java.net.URLEncoder.encode(probe, StandardCharsets.UTF_8));
            int code = r.andReturn().getResponse().getStatus();
            assertThat(code).as("search " + probe).isIn(200, 400);
            if (code == 200) {
                assertThat(r.andReturn().getResponse().getContentAsString()).as("search " + probe).contains("\"totalItems\":0");
            }
        }
        String mobile = m.getPerson().getMobile().e164();
        w.api.get(w.admin, LOG + "?search=" + java.net.URLEncoder.encode(mobile, StandardCharsets.UTF_8)).andExpect(jsonPath("$.totalItems").value(0));
        w.api.get(w.admin, LOG + "?search=Wanda").andExpect(jsonPath("$.totalItems").value(1));
        // filters are whitelists: an injected type, category, status
        for (String q : List.of("type=X%27%20OR%201=1", "category=a;drop", "status=SENT%27", "from=2026-13-40")) {
            assertThat(w.api.get(w.admin, LOG + "?" + q).andReturn().getResponse().getStatus()).as(q).isEqualTo(400);
        }
    }

    // ------------------------------------------------------------------ phones (N11, N12)

    /** The token hash is a keyed MAC (not any plain SHA-256 of the token), the body cannot name the owner, the hash or the society. */
    @Test
    void theRegistrationBelongsToTheSessionNotToTheBody() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member me = w.person("Dev Owner", Role.OWNER);
        Member other = w.person("Dev Other", Role.OWNER);
        NotificationWorld foreign = new NotificationWorld(login, mvc);
        String token = freshToken("SECTOKEN");
        LoggedIn phone = login.login(me, "MOBILE");
        UUID installation = UUID.randomUUID();
        String forged = "{\"platform\":\"ANDROID\",\"pushToken\":\"" + token + "\",\"appLanguage\":\"en\",\"memberId\":\"" + other.getId()
                + "\",\"societyId\":\"" + foreign.society + "\",\"sessionId\":\"" + UUID.randomUUID() + "\",\"pushTokenHash\":\""
                + "0".repeat(64) + "\",\"provider\":\"APNS\"}";
        register(phone, installation, forged).andExpect(status().isNoContent());
        Map<String, Object> row = owner.queryForMap("select member_id, society_id, session_id, provider, push_token_hash from device_registration "
                + "where installation_id = ?", installation);
        assertThat(row.get("member_id")).isEqualTo(me.getId());
        assertThat(row.get("society_id")).isEqualTo(w.society);
        assertThat(row.get("session_id")).isEqualTo(phone.sessionId());
        assertThat(row.get("provider")).as("provider follows the platform").isEqualTo("FCM");
        String hash = (String) row.get("push_token_hash");
        assertThat(hash).isNotEqualTo("0".repeat(64)).matches("[0-9a-f]{64}");
        assertThat(hash).as("keyed: not a plain SHA-256").isNotEqualTo(sha256(token)).isNotEqualTo(sha256("push-token|" + token));
    }

    /** Characters that could break a header, a URL path or a JSON payload are refused; nothing is stored. */
    @Test
    void hostileTokensAndBodiesAreRefusedAndNothingIsStored() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member me = w.person("Dev Hostile", Role.OWNER);
        LoggedIn phone = login.login(me, "MOBILE");
        UUID installation = UUID.randomUUID();
        for (String bad : List.of("abc\\r\\nBcc: x", "token with space 0123456789", "../../etc/passwd/0123456789", "a".repeat(513), "short",
                "tok%0d%0a0123456789012", "tok\\u202e0123456789012345", "\\\"}],\\\"x\\\":[{\\\"y\\\":\\\"0123456789", "tok;rm -rf 0123456789")) {
            assertThat(register(phone, installation, device(bad)).andReturn().getResponse().getStatus()).as(bad).isEqualTo(400);
        }
        for (String body : List.of("{}", "{\"platform\":\"WINDOWS\",\"pushToken\":\"" + "a".repeat(20) + "\",\"appLanguage\":\"en\"}",
                "{\"platform\":\"IOS\",\"pushToken\":\"" + "a".repeat(20) + "\",\"appLanguage\":\"xx\"}", "[]", "null")) {
            assertThat(register(phone, installation, body).andReturn().getResponse().getStatus()).as(body).isIn(400, 415);
        }
        mvc.perform(put("/api/v1/me/devices/not-a-uuid").header("Authorization", phone.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content(device(freshToken("SEC")))).andExpect(status().isBadRequest());
        assertThat(owner.queryForObject("select count(*) from device_registration where member_id = ?", Integer.class, me.getId())).isZero();
    }

    /** A person who knows another person's token string takes the phone over (documented: the token is the secret). Others keep theirs. */
    @Test
    void takingOverATokenNeedsTheTokenAndRemovesOnlyThatRegistration() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member a = w.person("Own A", Role.OWNER);
        Member b = w.person("Own B", Role.TENANT);
        LoggedIn pa = login.login(a, "MOBILE");
        LoggedIn pb = login.login(b, "MOBILE");
        UUID ia = UUID.randomUUID();
        UUID ib = UUID.randomUUID();
        String tokenA = freshToken("SECA");
        String tokenB = freshToken("SECB");
        register(pa, ia, device(tokenA)).andExpect(status().isNoContent());
        register(pb, ib, device(tokenB)).andExpect(status().isNoContent());
        // B cannot remove A's registration by A's installation id (204, nothing changes), nor register over A's installation id with B's token
        mvc.perform(delete("/api/v1/me/devices/" + ia).header("Authorization", pb.bearer())).andExpect(status().isNoContent());
        assertThat(owner.queryForObject("select count(*) from device_registration where member_id = ?", Integer.class, a.getId())).isEqualTo(1);
        register(pb, ia, device(tokenB)).andExpect(status().isNoContent());
        assertThat(owner.queryForList("select member_id from device_registration where installation_id = ?", UUID.class, ia))
                .as("same installation id and society: the newest login on that installation owns it").containsExactly(b.getId());
        assertThat(owner.queryForObject("select count(*) from device_registration where member_id = ?", Integer.class, a.getId())).isZero();
    }

    /** More than ten phones (also from several sessions of one person): the oldest ones go, ten stay. */
    @Test
    void atMostTenPhonesPerPersonAcrossSessions() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member a = w.person("Many Phones", Role.OWNER);
        List<UUID> installations = new ArrayList<>();
        for (int i = 0; i < 13; i++) {
            LoggedIn phone = login.login(a, "MOBILE");
            UUID id = UUID.randomUUID();
            installations.add(id);
            register(phone, id, device(freshToken("SECM" + i))).andExpect(status().isNoContent());
        }
        assertThat(owner.queryForObject("select count(*) from device_registration where member_id = ?", Integer.class, a.getId())).isEqualTo(10);
        assertThat(owner.queryForObject("select count(*) from device_registration where installation_id = ?", Integer.class, installations.get(12)))
                .as("the newest stays").isEqualTo(1);
    }

    /** A phone whose session ended in any way gets no push, though its registration row is still there. */
    @Test
    void aPhoneOfAnEndedSessionGetsNothing() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member a = w.person("Ended Session", Role.OWNER);
        PushTest.Clock.at(clock, java.time.LocalTime.NOON);
        LoggedIn phone = login.login(a, "MOBILE");
        register(phone, UUID.randomUUID(), device(freshToken("SECE"))).andExpect(status().isNoContent());
        owner.update("update login_session set ended_at = now() where id = ?", phone.sessionId());
        notice(w.society, a, "sec-ended-1");
        nts.process(w.society);
        assertThat(push.sentTo(a.getId())).isEmpty();
        assertThat(owner.queryForObject("select reason from delivery where recipient_member_id = ? and channel = 'PUSH'", String.class, a.getId()))
                .isEqualTo("NO_DEVICE");
    }

    // ------------------------------------------------------------------ own switches, society settings, test message

    /** Extra fields (member, society, id) in the body of N7 and N14 change nothing for anybody else. */
    @Test
    void switchesAndSettingsIgnoreExtraFieldsAndRolesAreChecked() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member me = w.person("Switcher", Role.OWNER);
        Member victim = w.person("Victim Switch", Role.OWNER);
        String body = "{\"memberId\":\"" + victim.getId() + "\",\"societyId\":\"" + UUID.randomUUID() + "\",\"preferences\":[{\"category\":\""
                + NotificationTestTypes.CATEGORY + "\",\"channel\":\"PUSH\",\"enabled\":false,\"memberId\":\"" + victim.getId() + "\"}]}";
        mvc.perform(put("/api/v1/me/notification-settings").header("Authorization", w.as(me).bearer()).contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isOk());
        assertThat(owner.queryForObject("select count(*) from notification_preference where member_id = ?", Integer.class, victim.getId())).isZero();
        assertThat(owner.queryForObject("select count(*) from notification_preference where member_id = ? and enabled = false", Integer.class,
                me.getId())).isEqualTo(1);
        // the mandatory Category and one that does not exist: refused, nothing saved
        for (String category : List.of("ACCOUNT", "NO_SUCH_CATEGORY", "COMMITTEE_ALERTS")) {
            assertThat(mvc.perform(put("/api/v1/me/notification-settings").header("Authorization", w.as(me).bearer())
                    .contentType(MediaType.APPLICATION_JSON).content("{\"preferences\":[{\"category\":\"" + category
                            + "\",\"channel\":\"EMAIL\",\"enabled\":false}]}")).andReturn().getResponse().getStatus()).as(category).isGreaterThanOrEqualTo(400);
        }
        // the inbox cannot be switched, a hostile channel text is refused
        assertThat(mvc.perform(put("/api/v1/me/notification-settings").header("Authorization", w.as(me).bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"preferences\":[{\"category\":\"" + NotificationTestTypes.CATEGORY + "\",\"channel\":\"IN_APP\",\"enabled\":false}]}"))
                .andReturn().getResponse().getStatus()).isGreaterThanOrEqualTo(400);

        // the society settings: residents, Committee member 403; Treasurer and Admin may; extra fields do not reach other societies
        NotificationWorld foreign = new NotificationWorld(login, mvc);
        String settings = "{\"societyId\":\"" + foreign.society + "\",\"id\":\"" + UUID.randomUUID() + "\",\"autoDuesReminders\":true,"
                + "\"dueSoonDays\":5,\"overdueRepeatDays\":7,\"tenantsIncluded\":true,\"residentBillPayment\":true}";
        for (Role role : List.of(Role.COMMITTEE_MEMBER, Role.OWNER, Role.TENANT, Role.FAMILY_MEMBER)) {
            LoggedIn who = w.as(w.person("No settings " + role, role));
            w.api.get(who, "/api/v1/notification-settings").andExpect(status().isForbidden());
            w.api.put(who, "/api/v1/notification-settings", settings).andExpect(status().isForbidden());
        }
        mvc.perform(put("/api/v1/notification-settings").contentType(MediaType.APPLICATION_JSON).content(settings)).andExpect(status().isUnauthorized());
        w.api.put(w.as(w.person("Tara Treasurer", Role.TREASURER)), "/api/v1/notification-settings", settings).andExpect(status().isOk());
        assertThat(owner.queryForObject("select count(*) from society_notification_settings where society_id = ?", Integer.class, foreign.society))
                .as("nothing written for the society named in the body").isZero();
        assertThat(owner.queryForObject("select count(*) from society_notification_settings where society_id = ?", Integer.class, w.society)).isEqualTo(1);
        // out-of-range values and a stale version
        w.api.put(w.admin, "/api/v1/notification-settings", settings.replace("\"dueSoonDays\":5", "\"dueSoonDays\":99")).andExpect(status().isBadRequest());
        w.api.put(w.admin, "/api/v1/notification-settings", settings).andExpect(status().isConflict());
    }

    /** The test message goes to the caller only, and a second session or the same person's other login does not give more than 3 an hour. */
    @Test
    void theTestMessageLimitHoldsAcrossSessionsAndTheBodyCannotNameAnotherPerson() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member me = w.person("Tester Me", Role.OWNER);
        Member other = w.person("Tester Other", Role.OWNER);
        w.confirmedEmail(other, "other.person@example.com");
        w.confirmedEmail(me, "me.person@example.com");
        PushTest.Clock.at(clock, java.time.LocalTime.NOON);
        String target = "{\"memberId\":\"" + other.getId() + "\",\"to\":\"" + other.getId() + "\"}";
        for (int i = 0; i < 3; i++) {
            LoggedIn session = i % 2 == 0 ? w.as(me) : login.login(me, "MOBILE"); // a new session each time
            mvc.perform(post("/api/v1/me/test-notification").header("Authorization", session.bearer()).contentType(MediaType.APPLICATION_JSON)
                    .content(target)).andExpect(status().isAccepted());
        }
        ResultActions fourth = mvc.perform(post("/api/v1/me/test-notification").header("Authorization", login.login(me, "WEB").bearer()));
        fourth.andExpect(status().isTooManyRequests());
        assertThat(fourth.andReturn().getResponse().getContentAsString()).contains("retryAt").doesNotContain("other.person");
        assertThat(email.callsFor(other.getId())).as("nothing went to the person named in the body").isEmpty();
        assertThat(owner.queryForObject("select count(*) from notification where recipient_member_id = ?", Integer.class, other.getId())).isZero();
        // another person and another society are not affected by my count
        mvc.perform(post("/api/v1/me/test-notification").header("Authorization", w.as(other).bearer())).andExpect(status().isAccepted());
        NotificationWorld foreign = new NotificationWorld(login, mvc);
        mvc.perform(post("/api/v1/me/test-notification").header("Authorization", foreign.admin.bearer())).andExpect(status().isAccepted());
    }

    // ------------------------------------------------------------------ e-mail confirmation: keyed hashes

    /** Neither stored hash can be found with plain SHA-256 over all 10^6 codes (the hash key is needed), and a dead code never shows up. */
    @Test
    void theStoredCodeHashNeedsTheServerKey() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Hash Check", Role.OWNER);
        String address = "hash.check." + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        owner.update("update person set email = ?, email_confirmed_at = null where id = (select person_id from society_member where id = ?)", address,
                m.getId());
        mvc.perform(post("/api/v1/me/email-confirmation").header("Authorization", w.as(m).bearer())).andExpect(status().isAccepted());
        Map<String, Object> row = owner.queryForMap("select id, code_hash, address_hash from email_confirmation where member_id = ?", m.getId());
        String codeHash = (String) row.get("code_hash");
        String id = String.valueOf(row.get("id"));
        for (int code = 0; code < 1_000_000; code++) {
            String c = String.format("%06d", code);
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            for (String form : new String[] {id + ":" + c, "emailcode:" + id + ":" + c, c}) {
                assertThat(HexFormat.of().formatHex(md.digest(form.getBytes(StandardCharsets.UTF_8)))).isNotEqualTo(codeHash);
            }
        }
        assertThat((String) row.get("address_hash")).isNotEqualTo(sha256(address.toLowerCase())).isNotEqualTo(sha256("email:" + address.toLowerCase()));
    }
}
