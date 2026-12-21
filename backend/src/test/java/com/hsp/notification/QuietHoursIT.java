package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Value;
import com.hsp.notification.config.F010NotificationTypes;
import com.hsp.notification.delivery.RecordingPushSender;
import com.hsp.notification.delivery.RecordingPushSender.RecordedPush;
import com.hsp.people.entity.Member;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * US-10, T-C4 (design 5.4, 5.9, traps 10 and 11): quiet hours hold Normal pushes until 07:00 India time (inbox and e-mail never held),
 * a held push whose item was read is not sent, 10 Normal pushes per person per hour, and Urgent goes at once (test-only type
 * {@code TEST_URGENT}). The clock is moved to the hour each test needs.
 */
@PushTest
class QuietHoursIT extends AbstractIntegrationTest {

    static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    @Autowired TestLogin login;
    @Autowired MockMvc mvc;
    @Autowired NotificationService notifications;
    @Autowired NotificationTestSupport nts;
    @Autowired TransactionTemplate tx;
    @Autowired MutableClock clock;
    @Autowired RecordingPushSender phones;
    @Autowired @Qualifier("recordingEmailSender") RecordingSender email;

    @BeforeEach
    void clean() {
        phones.reset();
        email.reset();
    }

    @AfterEach
    void resetClock() {
        phones.reset();
        email.reset();
        clock.reset();
    }

    private NotificationWorld world() throws Exception {
        return new NotificationWorld(login, mvc);
    }

    /** A person with a phone (registered through N11) and a confirmed e-mail address. */
    private Member personWithPhone(NotificationWorld w, String name) throws Exception {
        Member m = w.person(name, Role.OWNER);
        w.confirmedEmail(m, name.toLowerCase().replace(' ', '.') + "@example.com");
        LoggedIn session = login.login(m, "MOBILE");
        mvc.perform(put("/api/v1/me/devices/" + UUID.randomUUID()).header("Authorization", session.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"platform\":\"ANDROID\",\"pushToken\":\"tok-" + UUID.randomUUID() + "\",\"appLanguage\":\"en\"}"))
                .andExpect(status().isNoContent());
        return m;
    }

    private void notice(UUID society, Member m, String key) {
        SocietyContext.runAs(society, () -> tx.execute(s -> notifications.request(NotificationRequest.of(NotificationTestTypes.NOTICE).key(key)
                .recipients(RecipientRule.persons(m.getId())).value("flat", Value.text("Q-1")).value("amount", Value.omit())
                .value("when", Value.omit()).value("month", Value.omit()).value("note", Value.omit()).value("kind", Value.omit()).build())));
    }

    private void urgent(UUID society, Member m, String key) {
        SocietyContext.runAs(society, () -> tx.execute(s -> notifications.request(NotificationRequest.of(NotificationTestTypes.URGENT).key(key)
                .recipients(RecipientRule.persons(m.getId())).value("flat", Value.text("Q-1")).build())));
    }

    private Map<String, Object> push(Member m) {
        return nts.delivery(m.getId(), Channel.PUSH);
    }

    private static java.time.Instant at(Map<String, Object> delivery) {
        return ((Timestamp) delivery.get("next_attempt_at")).toInstant();
    }

    /** AC-10.1: at 22:30 the push is HELD till 07:00 next morning; inbox and e-mail are not held; at 07:00 it goes, once. */
    @Test
    void heldUntilSeven() throws Exception {
        PushTest.Clock.at(clock, LocalTime.of(22, 30));
        NotificationWorld w = world();
        Member m = personWithPhone(w, "Night Owl");
        notice(w.society, m, "test:night");
        nts.process(w.society);

        Map<String, Object> held = push(m);
        assertThat(held).containsEntry("status", "HELD");
        assertThat(at(held).atZone(IST).toLocalTime()).isEqualTo(LocalTime.of(7, 0));
        assertThat(at(held)).isAfter(clock.instant()).isBefore(clock.instant().plus(Duration.ofHours(9)));
        assertThat(nts.delivery(m.getId(), Channel.EMAIL)).containsEntry("status", "SENT");
        assertThat(nts.inboxOf(m.getId())).hasSize(1);
        assertThat(phones.sent()).isEmpty();

        clock.advance(Duration.between(clock.instant(), at(held)).minusSeconds(1));
        nts.process(w.society);
        assertThat(push(m)).containsEntry("status", "HELD");
        assertThat(phones.sent()).isEmpty();

        clock.advance(Duration.ofSeconds(2));
        nts.process(w.society);
        nts.process(w.society);
        assertThat(push(m)).containsEntry("status", "SENT");
        assertThat(phones.sentTo(m.getId())).hasSize(1);
    }

    /** AC-10.1 boundaries: 21:59 goes now, 22:00 is held, 07:00 goes now; the Category "Account" (test message) is never held. */
    @Test
    void boundariesAndAccountCategory() throws Exception {
        for (Object[] c : new Object[][] {{LocalTime.of(21, 59, 50), "QUEUED"}, {LocalTime.of(22, 0), "HELD"}, {LocalTime.of(6, 59, 50), "HELD"},
                {LocalTime.of(7, 0), "QUEUED"}}) {
            PushTest.Clock.at(clock, (LocalTime) c[0]);
            NotificationWorld w = world();
            Member m = personWithPhone(w, "Edge Case");
            notice(w.society, m, "test:edge");
            nts.expandOnly(w.society);
            assertThat(push(m)).as("at %s", c[0]).containsEntry("status", c[1]);
        }
        PushTest.Clock.at(clock, LocalTime.of(23, 30));
        NotificationWorld w = world();
        Member m = personWithPhone(w, "Account Test");
        SocietyContext.runAs(w.society, () -> tx.execute(s -> notifications.request(NotificationRequest.of(F010NotificationTypes.TEST_NOTIFICATION)
                .key("test:" + UUID.randomUUID()).recipients(RecipientRule.persons(m.getId())).build())));
        nts.process(w.society);
        assertThat(push(m)).containsEntry("status", "SENT");
    }

    /** AC-10.2: an Urgent type goes at once at night, and a Preference Off does not stop its push; it is not counted or limited. */
    @Test
    void urgentGoesAtOnceEvenIfOff() throws Exception {
        PushTest.Clock.at(clock, LocalTime.of(2, 15));
        NotificationWorld w = world();
        Member m = personWithPhone(w, "Urgent Person");
        w.preference(m, NotificationTestTypes.CATEGORY, "PUSH", false);
        urgent(w.society, m, "test:urgent");
        nts.process(w.society);
        assertThat(push(m)).containsEntry("status", "SENT");
        assertThat(phones.sentTo(m.getId())).singleElement().satisfies(p -> {
            assertThat(p.priority()).isEqualTo(com.hsp.notification.api.Priority.URGENT);
            assertThat(p.title()).isEqualTo("Urgent for Q-1");
        });
        notice(w.society, m, "test:normal-off");
        nts.process(w.society);
        assertThat(nts.deliveriesOf(m.getId())).filteredOn(d -> d.get("channel").equals("PUSH")).extracting(d -> d.get("reason"))
                .as("the Normal one is off by the Preference").contains("OFF_BY_YOU");

        // 10 Normal pushes in the hour, then Urgent still goes
        PushTest.Clock.at(clock, LocalTime.NOON);
        NotificationWorld day = world();
        Member busy = personWithPhone(day, "Busy Day");
        for (int i = 0; i < 10; i++) {
            notice(day.society, busy, "test:n" + i);
        }
        nts.process(day.society);
        urgent(day.society, busy, "test:urgent-after-ten");
        nts.process(day.society);
        assertThat(phones.sentTo(busy.getId())).hasSize(11);
        assertThat(phones.sentTo(busy.getId())).filteredOn(p -> p.priority() == com.hsp.notification.api.Priority.URGENT).hasSize(1);
    }

    /** AC-10.3: a HELD push whose Inbox item is read before 07:00 is Skipped "Already read"; an unread one of the same round goes. */
    @Test
    void readBeforeSevenIsSkipped() throws Exception {
        PushTest.Clock.at(clock, LocalTime.of(23, 0));
        NotificationWorld w = world();
        Member m = personWithPhone(w, "Early Reader");
        notice(w.society, m, "test:read");
        notice(w.society, m, "test:unread");
        nts.process(w.society);
        List<Map<String, Object>> items = nts.inboxOf(m.getId());
        assertThat(items).hasSize(2);
        UUID readItem = items.stream().filter(i -> i.get("title").equals("Notice for Q-1")).map(i -> (UUID) i.get("id")).findFirst().orElseThrow();
        LoggedIn web = w.as(m);
        mvc.perform(post("/api/v1/me/inbox-items/" + readItem + "/read").header("Authorization", web.bearer())).andExpect(status().isOk());

        PushTest.Clock.at(clock, LocalTime.of(7, 1));
        clock.advance(Duration.ofDays(1));
        nts.process(w.society);
        List<Map<String, Object>> pushes = nts.deliveriesOf(m.getId()).stream().filter(d -> d.get("channel").equals("PUSH")).toList();
        UUID readNotification = (UUID) items.stream().filter(i -> i.get("id").equals(readItem)).findFirst().orElseThrow().get("notification_id");
        assertThat(pushes).filteredOn(d -> d.get("notification_id").equals(readNotification)).singleElement()
                .satisfies(d -> assertThat(d).containsEntry("status", "SKIPPED").containsEntry("reason", "ALREADY_READ"));
        assertThat(pushes).filteredOn(d -> !d.get("notification_id").equals(readNotification)).singleElement()
                .satisfies(d -> assertThat(d).containsEntry("status", "SENT"));
        assertThat(phones.sentTo(m.getId())).extracting(RecordedPush::inboxItemId).doesNotContain(readItem).hasSize(1);
        assertThat(nts.attemptsOf((UUID) pushes.stream().filter(d -> d.get("notification_id").equals(readNotification)).findFirst().orElseThrow()
                .get("id"))).singleElement().satisfies(a -> assertThat(a).containsEntry("result", "NOT_SENT").containsEntry("reason", "ALREADY_READ"));
    }

    /** AC-10.4: the 11th Normal push within an hour is Skipped "Too many"; the Inbox items are all made; an hour later pushes go again. */
    @Test
    void eleventhNormalPushTooMany() throws Exception {
        PushTest.Clock.at(clock, LocalTime.of(10, 0));
        NotificationWorld w = world();
        Member m = personWithPhone(w, "Many Pushes");
        for (int i = 0; i < 11; i++) {
            notice(w.society, m, "test:many" + i);
        }
        nts.process(w.society);
        List<Map<String, Object>> pushes = nts.deliveriesOf(m.getId()).stream().filter(d -> d.get("channel").equals("PUSH")).toList();
        assertThat(pushes).extracting(d -> d.get("status")).filteredOn("SENT"::equals).hasSize(10);
        assertThat(pushes).filteredOn(d -> d.get("status").equals("SKIPPED")).singleElement()
                .satisfies(d -> assertThat(d).containsEntry("reason", "TOO_MANY"));
        assertThat(nts.inboxOf(m.getId())).hasSize(11);
        assertThat(nts.deliveriesOf(m.getId())).filteredOn(d -> d.get("channel").equals("EMAIL")).extracting(d -> d.get("status"))
                .as("e-mail is not limited by the push limit").containsOnly("SENT");
        assertThat(phones.sentTo(m.getId())).hasSize(10);

        clock.advance(Duration.ofMinutes(30));
        notice(w.society, m, "test:half-hour");
        nts.process(w.society);
        assertThat(phones.sentTo(m.getId())).as("still 10 in the last hour").hasSize(10);

        clock.advance(Duration.ofMinutes(31));
        notice(w.society, m, "test:next-hour");
        nts.process(w.society);
        assertThat(phones.sentTo(m.getId())).hasSize(11);
    }
}
