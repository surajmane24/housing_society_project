package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Value;
import com.hsp.people.entity.Member;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/** US-9 (AC-9.1 to AC-9.6), N6, N7: my own push and e-mail switches per Category. */
class PreferencesIT extends AbstractIntegrationTest {

    private static final String URL = "/api/v1/me/notification-settings";

    @Autowired TestLogin login;
    @Autowired MockMvc mvc;
    @Autowired NotificationService notifications;
    @Autowired NotificationTestSupport nts;
    @Autowired TransactionTemplate tx;
    @Autowired @Qualifier("recordingPushSender") RecordingSender push;
    @Autowired @Qualifier("recordingEmailSender") RecordingSender email;
    final JdbcTemplate owner = OwnerJdbc.template();

    @BeforeEach
    @AfterEach
    void clean() {
        push.reset();
        email.reset();
        push.setUp(true);
        email.setUp(true);
    }

    private static String put(String category, String channel, boolean enabled) {
        return "{\"preferences\":[{\"category\":\"" + category + "\",\"channel\":\"" + channel + "\",\"enabled\":" + enabled + "}]}";
    }

    private static String cat(String code) {
        return "$.categories[?(@.category=='" + code + "')]";
    }

    /** AC-9.1: each Category of my roles with switches for Push and E-mail, the inbox shown as always on. */
    @Test
    void categoriesByRole() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        LoggedIn owner = w.as(w.person("Olga Owner", Role.OWNER));
        w.api.get(owner, URL).andExpect(status().isOk()).andExpect(jsonPath(cat(NotificationTestTypes.CATEGORY) + ".inApp").value("ALWAYS"))
                .andExpect(jsonPath(cat(NotificationTestTypes.CATEGORY) + ".push.enabled").value(true))
                .andExpect(jsonPath(cat(NotificationTestTypes.CATEGORY) + ".email.enabled").value(true))
                .andExpect(jsonPath(cat(NotificationTestTypes.CATEGORY) + ".push.locked").value(false))
                .andExpect(jsonPath(cat(PreferenceTestCategories.MONEY_LIKE) + ".push.enabled").value(true))
                .andExpect(jsonPath(cat("COMMITTEE_ALERTS")).isEmpty()).andExpect(jsonPath("$.devices").value(0));
    }

    /** AC-9.6: "Committee alerts" only for Society Admin and Treasurer; the money-like Category not for family members. */
    @Test
    void committeeAlertsOnlyAdminTreasurer() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        for (Role role : Role.values()) {
            LoggedIn who = role == Role.SOCIETY_ADMIN ? w.admin : w.as(w.person("Pat " + role, role));
            boolean committee = role == Role.SOCIETY_ADMIN || role == Role.TREASURER;
            boolean money = role != Role.FAMILY_MEMBER;
            String json = w.api.get(who, URL).andReturn().getResponse().getContentAsString();
            assertThat(json.contains("\"COMMITTEE_ALERTS\"")).as("committee alerts shown to %s", role).isEqualTo(committee);
            assertThat(json.contains("\"" + PreferenceTestCategories.MONEY_LIKE + "\"")).as("money-like shown to %s", role).isEqualTo(money);
            assertThat(json.contains("\"ACCOUNT\"")).as("account shown to %s", role).isTrue();
            if (!committee) {
                // the switch of a Category that is not shown to me cannot be changed either
                w.api.put(who, URL, put("COMMITTEE_ALERTS", "PUSH", false)).andExpect(status().isBadRequest());
            }
            if (!money) {
                w.api.put(who, URL, put(PreferenceTestCategories.MONEY_LIKE, "EMAIL", false)).andExpect(status().isBadRequest());
            }
        }
    }

    /** AC-9.2: push Off for a Category: later Notifications get a push Delivery Skipped "Off by you"; the inbox item is still made. */
    @Test
    void pushOffSkipsButInboxMade() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Pia Push", Role.OWNER);
        w.confirmedEmail(m, "pia@example.com");
        LoggedIn me = w.as(m);
        w.api.put(me, URL, put(NotificationTestTypes.CATEGORY, "PUSH", false)).andExpect(status().isOk())
                .andExpect(jsonPath(cat(NotificationTestTypes.CATEGORY) + ".push.enabled").value(false))
                .andExpect(jsonPath(cat(NotificationTestTypes.CATEGORY) + ".email.enabled").value(true));
        notice(w.society, m, "pref-1");
        nts.process(w.society);
        assertThat(nts.delivery(m.getId(), Channel.PUSH)).containsEntry("status", "SKIPPED").containsEntry("reason", DeliveryReason.OFF_BY_YOU.name());
        assertThat(nts.delivery(m.getId(), Channel.EMAIL)).containsEntry("status", "SENT");
        assertThat(nts.inboxOf(m.getId())).hasSize(1);
        assertThat(push.callsFor(m.getId())).isEmpty();
        // switched On again: the next one goes out
        w.api.put(me, URL, put(NotificationTestTypes.CATEGORY, "PUSH", true)).andExpect(jsonPath(cat(NotificationTestTypes.CATEGORY) + ".push.enabled").value(true));
        notice(w.society, m, "pref-2");
        nts.process(w.society);
        assertThat(push.callsFor(m.getId())).hasSize(1);
        // one row per switch, however often it is changed
        assertThat(owner.queryForObject("select count(*) from notification_preference where member_id = ?", Integer.class, m.getId())).isEqualTo(1);
    }

    /** AC-9.3: "Account" is shown locked On; a change is refused with PREFERENCE_LOCKED and nothing else of the request is saved. */
    @Test
    void accountLocked() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Lena Locked", Role.OWNER);
        LoggedIn me = w.as(m);
        w.api.get(me, URL).andExpect(jsonPath(cat("ACCOUNT") + ".push.locked").value(true)).andExpect(jsonPath(cat("ACCOUNT") + ".push.enabled").value(true))
                .andExpect(jsonPath(cat("ACCOUNT") + ".email.locked").value(true)).andExpect(jsonPath(cat("ACCOUNT") + ".email.enabled").value(true));
        String both = "{\"preferences\":[{\"category\":\"" + NotificationTestTypes.CATEGORY + "\",\"channel\":\"PUSH\",\"enabled\":false},"
                + "{\"category\":\"ACCOUNT\",\"channel\":\"EMAIL\",\"enabled\":false}]}";
        w.api.put(me, URL, both).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("PREFERENCE_LOCKED"));
        w.api.put(me, URL, put("ACCOUNT", "PUSH", true)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("PREFERENCE_LOCKED"));
        w.api.get(me, URL).andExpect(jsonPath(cat(NotificationTestTypes.CATEGORY) + ".push.enabled").value(true))
                .andExpect(jsonPath(cat("ACCOUNT") + ".email.enabled").value(true));
        assertThat(owner.queryForObject("select count(*) from notification_preference where member_id = ?", Integer.class, m.getId())).isZero();
        // even a switch set directly in the database cannot weaken the locked Category when a Notification is made
        w.preference(m, "ACCOUNT", "EMAIL", false);
        w.confirmedEmail(m, "lena@example.com");
        SocietyContext.runAs(w.society, () -> tx.execute(s -> notifications.request(NotificationRequest.of("TEST_NOTIFICATION").key("lock-1")
                .recipients(RecipientRule.persons(m.getId())).build())));
        nts.process(w.society);
        assertThat(nts.delivery(m.getId(), Channel.EMAIL)).containsEntry("status", "SENT");
    }

    /** AC-9.4: a new person has every switch On; a Category that is Off by default (BR-19) starts Off. */
    @Test
    void newPersonAllOn() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        LoggedIn me = w.as(w.person("Nora New", Role.TENANT));
        String json = w.api.get(me, URL).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(com.jayway.jsonpath.JsonPath.<List<Boolean>>read(json, "$.categories[?(@.category!='" + PreferenceTestCategories.PROMO + "')].push.enabled"))
                .isNotEmpty().containsOnly(true);
        assertThat(com.jayway.jsonpath.JsonPath.<List<Boolean>>read(json, "$.categories[?(@.category!='" + PreferenceTestCategories.PROMO + "')].email.enabled"))
                .isNotEmpty().containsOnly(true);
        w.api.get(me, URL).andExpect(jsonPath(cat(PreferenceTestCategories.PROMO) + ".push.enabled").value(false))
                .andExpect(jsonPath(cat(PreferenceTestCategories.PROMO) + ".email.enabled").value(false));
        // switching a promotional Category On is a saved choice
        w.api.put(me, URL, put(PreferenceTestCategories.PROMO, "PUSH", true)).andExpect(jsonPath(cat(PreferenceTestCategories.PROMO) + ".push.enabled").value(true))
                .andExpect(jsonPath(cat(PreferenceTestCategories.PROMO) + ".email.enabled").value(false));
    }

    /** AC-9.5: the switches belong to me in this society; nobody else, the committee included, can read or change them. */
    @Test
    void committeeCannotSeeOrChange() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Mia Mine", Role.OWNER);
        Member other = w.person("Otto Other", Role.OWNER);
        LoggedIn me = w.as(m);
        w.api.put(me, URL, put(NotificationTestTypes.CATEGORY, "EMAIL", false)).andExpect(status().isOk());
        // the admin sees and changes only his own, also when the request names another member
        w.api.get(w.admin, URL).andExpect(jsonPath(cat(NotificationTestTypes.CATEGORY) + ".email.enabled").value(true));
        String hostile = "{\"memberId\":\"" + m.getId() + "\",\"preferences\":[{\"memberId\":\"" + m.getId() + "\",\"category\":\""
                + NotificationTestTypes.CATEGORY + "\",\"channel\":\"EMAIL\",\"enabled\":true}]}";
        w.api.put(w.admin, URL, hostile);
        w.api.get(me, URL).andExpect(jsonPath(cat(NotificationTestTypes.CATEGORY) + ".email.enabled").value(false));
        w.api.get(w.as(other), URL).andExpect(jsonPath(cat(NotificationTestTypes.CATEGORY) + ".email.enabled").value(true));
        assertThat(owner.queryForObject("select count(*) from notification_preference where member_id = ? and enabled", Integer.class, m.getId())).isZero();
        // another society never sees these rows either
        NotificationWorld w2 = new NotificationWorld(login, mvc);
        w2.api.get(w2.admin, URL).andExpect(jsonPath(cat(NotificationTestTypes.CATEGORY) + ".email.enabled").value(true));
        // no login: 401
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(URL)).andExpect(status().isUnauthorized());
    }

    /** Refused input: unknown or shouted Category, the inbox, a channel that is no switch, empty and oversized lists, hostile text. */
    @Test
    void refusedInput() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Ivy Input", Role.OWNER);
        LoggedIn me = w.as(m);
        for (String bad : List.of(put("NO_SUCH_CATEGORY", "PUSH", false), put("lower", "PUSH", false), put("<b>x</b>", "PUSH", false),
                put("TEST_NOTICES\\u0000", "PUSH", false), put(NotificationTestTypes.CATEGORY, "IN_APP", false), put(NotificationTestTypes.CATEGORY, "SMS", false),
                put(NotificationTestTypes.CATEGORY, "FAX", false), put(NotificationTestTypes.CATEGORY, "push", false), "{\"preferences\":[]}", "{}",
                "{\"preferences\":[{\"category\":\"" + NotificationTestTypes.CATEGORY + "\",\"channel\":\"PUSH\"}]}",
                "{\"preferences\":[{\"category\":\"" + NotificationTestTypes.CATEGORY + "\",\"channel\":\"PUSH\",\"enabled\":\"yes\"}]}",
                "{\"preferences\":[null]}")) {
            assertThat(w.api.put(me, URL, bad).andReturn().getResponse().getStatus()).as(bad).isEqualTo(400);
        }
        // a good and a bad switch together: nothing is saved
        String mixed = "{\"preferences\":[{\"category\":\"" + NotificationTestTypes.CATEGORY + "\",\"channel\":\"PUSH\",\"enabled\":false},"
                + "{\"category\":\"NO_SUCH\",\"channel\":\"PUSH\",\"enabled\":false}]}";
        w.api.put(me, URL, mixed).andExpect(status().isBadRequest());
        assertThat(owner.queryForObject("select count(*) from notification_preference where member_id = ?", Integer.class, m.getId())).isZero();
        // more than 100 items
        String many = "{\"preferences\":[" + String.join(",", java.util.Collections.nCopies(101, "{\"category\":\"" + NotificationTestTypes.CATEGORY
                + "\",\"channel\":\"PUSH\",\"enabled\":false}")) + "]}";
        w.api.put(me, URL, many).andExpect(status().isBadRequest());
        // the same switch twice: the last one wins, one row
        String twice = "{\"preferences\":[{\"category\":\"" + NotificationTestTypes.CATEGORY + "\",\"channel\":\"PUSH\",\"enabled\":false},"
                + "{\"category\":\"" + NotificationTestTypes.CATEGORY + "\",\"channel\":\"PUSH\",\"enabled\":true}]}";
        w.api.put(me, URL, twice).andExpect(status().isOk()).andExpect(jsonPath(cat(NotificationTestTypes.CATEGORY) + ".push.enabled").value(true));
        assertThat(owner.queryForObject("select count(*) from notification_preference where member_id = ?", Integer.class, m.getId())).isEqualTo(1);
    }

    /** The e-mail line: own address only, confirmed or not; the Channels this server has set up. */
    @Test
    void emailAndChannelsOfTheScreen() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Eva Email", Role.OWNER);
        LoggedIn me = w.as(m);
        w.api.get(me, URL).andExpect(jsonPath("$.email.confirmed").value(false)).andExpect(jsonPath("$.channels.email").value("SET_UP"))
                .andExpect(jsonPath("$.channels.push").value("SET_UP"));
        w.confirmedEmail(m, "eva@example.com");
        w.api.get(me, URL).andExpect(jsonPath("$.email.address").value("eva@example.com")).andExpect(jsonPath("$.email.confirmed").value(true));
        push.setUp(false);
        w.api.get(me, URL).andExpect(jsonPath("$.channels.push").value("NOT_SET_UP"));
    }

    /** Two saves of the same person at once: no error, one row per switch. */
    @Test
    void parallelSavesGiveOneRowPerSwitch() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Pat Parallel", Role.OWNER);
        LoggedIn me = w.as(m);
        ExecutorService pool = Executors.newFixedThreadPool(6);
        try {
            for (int round = 0; round < 3; round++) {
                List<Future<Integer>> results = new java.util.ArrayList<>();
                for (int i = 0; i < 6; i++) {
                    boolean on = i % 2 == 0;
                    Callable<Integer> call = () -> w.api.put(me, URL, put(PreferenceTestCategories.PROMO, "EMAIL", on)).andReturn().getResponse().getStatus();
                    results.add(pool.submit(call));
                }
                for (Future<Integer> f : results) {
                    assertThat(f.get()).isEqualTo(200);
                }
            }
        } finally {
            pool.shutdownNow();
        }
        assertThat(owner.queryForObject("select count(*) from notification_preference where member_id = ?", Integer.class, m.getId())).isEqualTo(1);
    }

    private void notice(UUID society, Member m, String key) {
        SocietyContext.runAs(society, () -> tx.execute(s -> notifications.request(NotificationRequest.of(NotificationTestTypes.NOTICE).key(key)
                .recipients(RecipientRule.persons(m.getId())).value("flat", Value.text("C-303")).value("amount", Value.omit())
                .value("when", Value.omit()).value("month", Value.omit()).value("note", Value.omit()).value("kind", Value.omit()).build())));
    }
}
