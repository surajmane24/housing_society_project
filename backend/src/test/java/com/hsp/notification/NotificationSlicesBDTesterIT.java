package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
import com.hsp.notification.delivery.RecordingPushSender;
import com.hsp.people.entity.Member;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * TESTER (F-010 round 3, slices B to D): checks the developer tests do not make from another side. The push token is searched in every
 * table (OBS-5), two persons take the same phone at the same moment, the log search never finds a person by e-mail address, and the
 * e-mail confirmation code still goes out when every switch of the person is Off (Category "Account", AC-6.2, AC-9.3).
 */
@PushTest
@ExtendWith(OutputCaptureExtension.class)
class NotificationSlicesBDTesterIT extends AbstractIntegrationTest {

    @Autowired TestLogin login;
    @Autowired MockMvc mvc;
    @Autowired NotificationService notifications;
    @Autowired NotificationTestSupport nts;
    @Autowired TransactionTemplate tx;
    @Autowired MutableClock clock;
    @Autowired RecordingPushSender phones;
    @Autowired DeviceTokens tokens;
    @Autowired @org.springframework.beans.factory.annotation.Qualifier("recordingEmailSender") RecordingSender email;
    final JdbcTemplate owner = OwnerJdbc.template();

    @BeforeEach
    void noon() {
        phones.reset();
        email.reset();
        PushTest.Clock.at(clock, java.time.LocalTime.NOON);
    }

    @AfterEach
    void resetClock() {
        phones.reset();
        clock.reset();
    }

    private org.springframework.test.web.servlet.ResultActions register(LoggedIn phone, UUID installation, String token) throws Exception {
        return mvc.perform(put("/api/v1/me/devices/" + installation).header("Authorization", phone.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"platform\":\"ANDROID\",\"pushToken\":\"" + token + "\",\"appLanguage\":\"en\"}"));
    }

    private void notice(UUID society, Member m, String key) {
        SocietyContext.runAs(society, () -> tx.execute(s -> notifications.request(NotificationRequest.of(NotificationTestTypes.NOTICE).key(key)
                .recipients(RecipientRule.persons(m.getId())).value("flat", Value.text("C-303")).value("amount", Value.omit())
                .value("when", Value.omit()).value("month", Value.omit()).value("note", Value.omit()).value("kind", Value.omit()).build())));
    }

    /** Number of rows (any table except the registration itself) whose text holds {@code needle}. */
    private List<String> tablesHolding(String needle) {
        List<String> tables = owner.queryForList("select table_name from information_schema.tables where table_schema = 'public' "
                + "and table_type = 'BASE TABLE' and table_name <> 'device_registration' and table_name <> 'flyway_schema_history'", String.class);
        List<String> found = new ArrayList<>();
        for (String t : tables) {
            Integer n = owner.queryForObject("select count(*) from \"" + t + "\" x where x::text like ?", Integer.class, "%" + needle + "%");
            if (n != null && n > 0) {
                found.add(t + " (" + n + ")");
            }
        }
        return found;
    }

    /** OBS-5, AC-7.8, AC-8.7, AC-13.4: the token lives only in device_registration; not in answers, logs, attempts, audit, any other table. */
    @Test
    void theTokenIsInDeviceRegistrationAndNowhereElse(CapturedOutput output) throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Tok Tester", Role.OWNER);
        w.confirmedEmail(m, "tok.tester@example.com");
        String token = "QATOKEN" + UUID.randomUUID().toString().replace("-", "") + ":APA91bQa";
        LoggedIn phone = login.login(m, "MOBILE");
        UUID installation = UUID.randomUUID();
        StringBuilder answers = new StringBuilder();
        answers.append(register(phone, installation, token).andExpect(status().isNoContent()).andReturn().getResponse().getContentAsString());
        answers.append(register(phone, installation, token).andExpect(status().isNoContent()).andReturn().getResponse().getContentAsString());
        // a push for a normal Notification and one for the test message, then the log (list and details) and the person's own screens
        notice(w.society, m, "tok-1");
        nts.process(w.society);
        LoggedIn web = w.as(m);
        answers.append(mvc.perform(post("/api/v1/me/test-notification").header("Authorization", web.bearer())).andExpect(status().isAccepted()).andReturn()
                .getResponse().getContentAsString());
        assertThat(phones.sent()).as("the recording phone got both pushes").hasSize(2);
        String list = w.api.get(w.admin, "/api/v1/notifications").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        answers.append(list);
        List<UUID> ids = owner.queryForList("select id from notification where recipient_member_id = ?", UUID.class, m.getId());
        assertThat(ids).hasSize(2);
        for (UUID id : ids) {
            answers.append(w.api.get(w.admin, "/api/v1/notifications/" + id).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        }
        answers.append(w.api.get(web, "/api/v1/me/notification-settings").andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        answers.append(w.api.get(web, "/api/v1/me").andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(answers.toString()).as("answers of the API").doesNotContain(token).doesNotContain("QATOKEN");
        assertThat(tablesHolding("QATOKEN")).as("tables other than device_registration that hold the token").isEmpty();
        // the person logs out: the registration goes, and still nothing holds the token
        mvc.perform(delete("/api/v1/me/devices/" + installation).header("Authorization", phone.bearer())).andExpect(status().isNoContent());
        assertThat(owner.queryForObject("select count(*) from device_registration where push_token_hash = ?", Integer.class, tokens.hash(token))).isZero();
        assertThat(tablesHolding("QATOKEN")).isEmpty();
        assertThat(output.getAll()).as("application log").doesNotContain(token).doesNotContain("QATOKEN");
    }

    /** AC-7.4: the same phone (one token) taken over by two persons at the same moment ends with one owner and no server error. */
    @Test
    void twoPersonsTakeTheSamePhoneAtOnce() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member a = w.person("Phone A", Role.OWNER);
        Member b = w.person("Phone B", Role.TENANT);
        String token = "QAPHONE" + UUID.randomUUID().toString().replace("-", "");
        LoggedIn pa = login.login(a, "MOBILE");
        LoggedIn pb = login.login(b, "MOBILE");
        UUID ia = UUID.randomUUID();
        UUID ib = UUID.randomUUID();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 5; round++) {
                CountDownLatch go = new CountDownLatch(1);
                Future<Integer> fa = pool.submit(() -> {
                    go.await();
                    return register(pa, ia, token).andReturn().getResponse().getStatus();
                });
                Future<Integer> fb = pool.submit(() -> {
                    go.await();
                    return register(pb, ib, token).andReturn().getResponse().getStatus();
                });
                go.countDown();
                assertThat(fa.get()).as("A, round " + round).isEqualTo(204);
                assertThat(fb.get()).as("B, round " + round).isEqualTo(204);
                assertThat(owner.queryForList("select member_id from device_registration where push_token_hash = ?", UUID.class, tokens.hash(token)))
                        .as("one phone, one owner, round " + round).hasSize(1);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    /** AC-13.1 / AC-13.4: the search is by Recipient name; an e-mail address (or a part of it) finds nothing, and no list row shows it. */
    @Test
    void logSearchNeverFindsAPersonByAddress() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Mira Searchable", Role.OWNER);
        String local = "zq9x" + UUID.randomUUID().toString().substring(0, 6);
        w.confirmedEmail(m, local + "@example.com");
        notice(w.society, m, "search-1");
        nts.process(w.society);
        w.api.get(w.admin, "/api/v1/notifications?search=Mira").andExpect(jsonPath("$.totalItems").value(1));
        w.api.get(w.admin, "/api/v1/notifications?search=" + local).andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(0));
        w.api.get(w.admin, "/api/v1/notifications?search=example.com").andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(0));
        String all = w.api.get(w.admin, "/api/v1/notifications").andReturn().getResponse().getContentAsString();
        assertThat(all).doesNotContain(local + "@example.com");
    }

    /** AC-6.2 + AC-9.3: "Account" cannot be switched off. Even with every switch Off in the database the code is e-mailed. */
    @Test
    void theConfirmationCodeGoesOutWhenEverySwitchIsOff() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Switch Off", Role.OWNER);
        String address = "off." + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        owner.update("update person set email = ?, email_confirmed_at = null where id = (select person_id from society_member where id = ?)", address,
                m.getId());
        for (String category : List.of("ACCOUNT", NotificationTestTypes.CATEGORY)) {
            w.preference(m, category, "EMAIL", false);
            w.preference(m, category, "PUSH", false);
        }
        // late in the evening as well: the code is an e-mail, quiet hours hold pushes only
        PushTest.Clock.at(clock, java.time.LocalTime.of(23, 30));
        LoggedIn web = w.as(m);
        mvc.perform(post("/api/v1/me/email-confirmation").header("Authorization", web.bearer())).andExpect(status().isAccepted());
        assertThat(email.callsFor(m.getId())).as("the code e-mail").hasSize(1);
        assertThat(email.callsFor(m.getId()).get(0).body()).containsPattern("[0-9]{6}");
    }
}
