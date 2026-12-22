package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Value;
import com.hsp.notification.repository.InboxItemRepository;
import com.hsp.notification.repository.NotificationRepository;
import com.hsp.notification.service.NotificationWorker;
import com.hsp.people.entity.Member;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * AC-18.2 (design 11.2): as the application role, a society sees only its own rows in every notification table of slice A, an
 * unbound connection none; the worker of one society never touches another's requests; the inbox endpoints never show another
 * society's item. (The e-mail code and phone tables get their rows in slices B and C; their policies are in RlsInventoryIT.)
 */
class NotificationIsolationIT extends AbstractIntegrationTest {

    static final List<String> TABLES = List.of("notification_request", "notification", "inbox_item", "delivery", "delivery_attempt",
            "notification_preference", "society_notification_settings");

    @Autowired TestLogin login;
    @Autowired MockMvc mvc;
    @Autowired NotificationService notifications;
    @Autowired NotificationTestSupport nts;
    @Autowired NotificationWorker worker;
    @Autowired InboxItemRepository inbox;
    @Autowired NotificationRepository notificationRepository;
    @Autowired JdbcTemplate appJdbc;
    @Autowired TransactionTemplate tx;
    @Autowired @Qualifier("recordingPushSender") RecordingSender push;
    final JdbcTemplate owner = OwnerJdbc.template();

    @BeforeEach
    @AfterEach
    void clean() {
        push.reset();
    }

    private void notice(UUID society, UUID member, String key) {
        SocietyContext.runAs(society, () -> tx.execute(s -> notifications.request(NotificationRequest.of(NotificationTestTypes.NOTICE).key(key)
                .recipients(RecipientRule.persons(member)).value("flat", Value.text("I-1")).value("amount", Value.omit()).value("when", Value.omit())
                .value("month", Value.omit()).value("note", Value.omit()).value("kind", Value.omit()).build())));
    }

    private NotificationWorld world(String name) throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person(name, Role.OWNER);
        w.preference(m, NotificationTestTypes.CATEGORY, "EMAIL", false);
        w.settings(true, true);
        notice(w.society, m.getId(), "iso:1");
        nts.process(w.society);
        return w;
    }

    @Test
    void everyTableShowsOnlyTheBoundSociety() throws Exception {
        NotificationWorld a = world("Iso A");
        NotificationWorld b = world("Iso B");
        for (String table : TABLES) {
            assertThat(owner.queryForObject("select count(*) from " + table + " where society_id = ?", Long.class, b.society)).as("B has " + table)
                    .isPositive();
            long other = SocietyContext.runAs(a.society, () -> tx.execute(s -> appJdbc.queryForObject(
                    "select count(*) from " + table + " where society_id = ?", Long.class, b.society)));
            long mine = SocietyContext.runAs(a.society, () -> tx.execute(s -> appJdbc.queryForObject(
                    "select count(*) from " + table + " where society_id = ?", Long.class, a.society)));
            assertThat(other).as("A sees B in " + table).isZero();
            assertThat(mine).as("A sees A in " + table).isPositive();
            assertThat(tx.<Long>execute(s -> appJdbc.queryForObject("select count(*) from " + table, Long.class))).as("unbound sees " + table)
                    .isZero();
        }
        List<com.hsp.notification.entity.InboxItem> items = SocietyContext.runAs(a.society, () -> tx.execute(s -> inbox.findAll()));
        assertThat(items).isNotEmpty().allSatisfy(i -> assertThat(i.getSocietyId())
                .isEqualTo(a.society));
        List<com.hsp.notification.entity.Notification> all = SocietyContext.runAs(a.society, () -> tx.execute(s -> notificationRepository.findAll()));
        assertThat(all).isNotEmpty()
                .allSatisfy(n -> assertThat(n.getSocietyId()).isEqualTo(a.society));
    }

    @Test
    void theWorkerOfOneSocietyNeverTouchesAnother() throws Exception {
        NotificationWorld a = world("Work A");
        NotificationWorld b = world("Work B");
        Member other = b.person("Waiting B", Role.OWNER);
        notice(b.society, other.getId(), "iso:waiting");
        SocietyContext.runAs(a.society, worker::runFor);
        assertThat(nts.request(b.society, NotificationTestTypes.NOTICE, "iso:waiting").get("status")).isEqualTo("PENDING");
        nts.process(b.society);
        assertThat(nts.request(b.society, NotificationTestTypes.NOTICE, "iso:waiting").get("status")).isEqualTo("DONE");
        String itemOfB = owner.queryForObject("select id::text from inbox_item where recipient_member_id = ?", String.class, other.getId());
        a.api.get(a.admin, "/api/v1/me/inbox-items/" + itemOfB).andExpect(
                org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isNotFound());
    }
}
