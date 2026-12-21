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
import com.hsp.flat.FlatApi;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Value;
import com.hsp.people.entity.Member;
import java.time.LocalDate;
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

/** US-13 (AC-13.1 to AC-13.4), N15, N16: the notification log of the society for the committee. */
class NotificationLogIT extends AbstractIntegrationTest {

    private static final String LOG = "/api/v1/notifications";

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
    }

    private void notice(UUID society, Member m, UUID flat, String key) {
        SocietyContext.runAs(society, () -> tx.execute(s -> {
            NotificationRequest.Builder b = NotificationRequest.of(NotificationTestTypes.NOTICE).key(key).recipients(RecipientRule.persons(m.getId()))
                    .value("flat", Value.text("C-303")).value("amount", Value.omit()).value("when", Value.omit()).value("month", Value.omit())
                    .value("note", Value.omit()).value("kind", Value.omit());
            if (flat != null) {
                b.flat(flat);
            }
            return notifications.request(b.build());
        }));
    }

    private UUID notificationOf(Member m, String type) {
        return owner.queryForObject("select id from notification where recipient_member_id = ? and type = ? order by created_at desc limit 1", UUID.class,
                m.getId(), type);
    }

    /** AC-13.1: newest first, 20 a page; filters type, Category, status, flat, date range; search by Recipient name; Channels with status and reason. */
    @Test
    void filtersSearchPaging() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        UUID f1 = w.flat("L-101");
        UUID f2 = w.flat("L-102");
        Member olga = w.person("Olga Log", Role.OWNER);
        Member omar = w.person("Omar Log", Role.OWNER);
        w.confirmedEmail(olga, "olga@example.com");
        notice(w.society, olga, f1, "log-olga");
        nts.process(w.society);
        notice(w.society, omar, f2, "log-omar");
        nts.process(w.society);
        SocietyContext.runAs(w.society, () -> tx.execute(s -> notifications.request(NotificationRequest.of(PreferenceTestCategories.EMAIL_ONLY).key("log-mail")
                .recipients(RecipientRule.persons(omar.getId())).build())));
        nts.process(w.society);

        w.api.get(w.admin, LOG).andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(3)).andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.items[0].type").value(PreferenceTestCategories.EMAIL_ONLY))
                .andExpect(jsonPath("$.items[0].deliveries[0].channel").value("IN_APP")).andExpect(jsonPath("$.items[0].deliveries[0].status").value("SKIPPED"))
                .andExpect(jsonPath("$.items[0].deliveries[0].reason").value("NO_INBOX"))
                .andExpect(jsonPath("$.items[0].recipientName").value("Omar Log"));
        // per Channel: inbox Sent, push Sent, e-mail Sent for Olga; e-mail Skipped "No confirmed e-mail" for Omar; the flat label is shown
        String body = w.api.get(w.admin, LOG + "?type=" + NotificationTestTypes.NOTICE + "&search=olga").andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].flatLabel").value(org.hamcrest.Matchers.endsWith("L-101"))).andExpect(jsonPath("$.items[0].recipientName").value("Olga Log"))
                .andExpect(jsonPath("$.items[0].deliveries.length()").value(3)).andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("olga@example.com").doesNotContain("Notice for");
        w.api.get(w.admin, LOG + "?type=" + NotificationTestTypes.NOTICE + "&flatId=" + f2).andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].recipientName").value("Omar Log"))
                .andExpect(jsonPath("$.items[0].deliveries[?(@.channel=='EMAIL')].reason").value("NO_CONFIRMED_EMAIL"));
        w.api.get(w.admin, LOG + "?status=SKIPPED").andExpect(jsonPath("$.totalItems").value(2)).andExpect(jsonPath("$.items[*].recipientName").value(org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is("Omar Log"))));
        w.api.get(w.admin, LOG + "?status=FAILED").andExpect(jsonPath("$.totalItems").value(0));
        w.api.get(w.admin, LOG + "?category=" + NotificationTestTypes.CATEGORY).andExpect(jsonPath("$.totalItems").value(3));
        w.api.get(w.admin, LOG + "?category=COMMITTEE_ALERTS").andExpect(jsonPath("$.totalItems").value(0));
        // the date range is in IST and both ends are included
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));
        w.api.get(w.admin, LOG + "?from=" + today.minusDays(1) + "&to=" + today.plusDays(1)).andExpect(jsonPath("$.totalItems").value(3));
        w.api.get(w.admin, LOG + "?from=" + today.minusDays(10) + "&to=" + today.minusDays(5)).andExpect(jsonPath("$.totalItems").value(0));
        w.api.get(w.admin, LOG + "?search=%").andExpect(jsonPath("$.totalItems").value(0));
        w.api.get(w.admin, LOG + "?search=_mar").andExpect(jsonPath("$.totalItems").value(0));
        w.api.get(w.admin, LOG + "?search=LOG").andExpect(jsonPath("$.totalItems").value(3));
        // refused filters
        for (String bad : List.of("type=no_such", "type=NO_SUCH_TYPE", "category=%27%3Bdrop", "status=DONE", "status=sent", "from=" + today + "&to=" + today.minusDays(1),
                "from=" + today.minusDays(100) + "&to=" + today, "search=" + "x".repeat(51), "search=a\u0000b", "search=a\nb", "from=2026-13-40", "flatId=not-a-uuid",
                "size=101", "sort=type,asc")) {
            assertThat(w.api.get(w.admin, LOG + "?" + bad).andReturn().getResponse().getStatus()).as(bad).isEqualTo(400);
        }
    }

    /** AC-13.1: 20 a page, newest first. */
    @Test
    void pagingNewestFirst() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Paula Pages", Role.OWNER);
        for (int i = 0; i < 25; i++) {
            notice(w.society, m, null, "page-" + i);
            nts.expandOnly(w.society);
        }
        w.api.get(w.admin, LOG).andExpect(jsonPath("$.totalItems").value(25)).andExpect(jsonPath("$.items.length()").value(20));
        w.api.get(w.admin, LOG + "?page=1").andExpect(jsonPath("$.items.length()").value(5));
        String first = FlatApi.read(w.api.get(w.admin, LOG), "$.items[0].createdAt");
        String last = FlatApi.read(w.api.get(w.admin, LOG + "?page=1"), "$.items[4].createdAt");
        assertThat(java.time.Instant.parse(first)).isAfterOrEqualTo(java.time.Instant.parse(last));
    }

    /** AC-13.2: the Treasurer sees only "Bills and payments" and "Committee alerts"; the Society Admin sees all; a Category outside is nothing / 404. */
    @Test
    void treasurerSeesMoneyAndCommitteeOnly() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Mina Money", Role.OWNER);
        notice(w.society, m, null, "cat-a");
        notice(w.society, m, null, "cat-b");
        notice(w.society, m, null, "cat-c");
        // the status filter below reads Delivery statuses: wait till none is left Queued (CI flake 50828196785, a worker round in between)
        nts.processAndSettle(w.society, m.getId());
        List<UUID> ids = owner.queryForList("select id from notification where recipient_member_id = ? order by created_at, id", UUID.class, m.getId());
        // the real Categories exist only with later slices: relabel two rows as the Treasurer's two Categories
        owner.update("update notification set category = 'BILLS_PAYMENTS' where id = ?", ids.get(0));
        owner.update("update notification set category = 'COMMITTEE_ALERTS' where id = ?", ids.get(1));
        LoggedIn treasurer = w.as(w.person("Tara Treasurer", Role.TREASURER));
        w.api.get(treasurer, LOG).andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(2))
                .andExpect(jsonPath("$.items[*].category").value(org.hamcrest.Matchers.containsInAnyOrder("BILLS_PAYMENTS", "COMMITTEE_ALERTS")));
        w.api.get(treasurer, LOG + "?category=" + NotificationTestTypes.CATEGORY).andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(0));
        w.api.get(treasurer, LOG + "?category=COMMITTEE_ALERTS").andExpect(jsonPath("$.totalItems").value(1));
        w.api.get(treasurer, LOG + "?status=SENT").andExpect(jsonPath("$.totalItems").value(2));
        w.api.get(treasurer, LOG + "/" + ids.get(0)).andExpect(status().isOk());
        w.api.get(treasurer, LOG + "/" + ids.get(1)).andExpect(status().isOk());
        w.api.get(treasurer, LOG + "/" + ids.get(2)).andExpect(status().isNotFound());
        // the Admin sees all three
        w.api.get(w.admin, LOG).andExpect(jsonPath("$.totalItems").value(3));
        w.api.get(w.admin, LOG + "/" + ids.get(2)).andExpect(status().isOk());
        // Committee member, residents and the person himself: 403
        for (Role role : List.of(Role.COMMITTEE_MEMBER, Role.OWNER, Role.TENANT, Role.FAMILY_MEMBER)) {
            LoggedIn who = w.as(w.person("Nobody " + role, role));
            w.api.get(who, LOG).andExpect(status().isForbidden());
            w.api.get(who, LOG + "/" + ids.get(0)).andExpect(status().isForbidden());
        }
        w.api.get(w.as(m), LOG).andExpect(status().isForbidden());
    }

    /** AC-13.4: title and body as sent, the masked address, the attempts; no token, no full address, no code; 90 days and other societies are 404. */
    @Test
    void detailMaskedNoToken() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Dina Detail", Role.OWNER);
        w.confirmedEmail(m, "dina@example.com");
        notice(w.society, m, null, "detail-1");
        nts.process(w.society);
        UUID id = notificationOf(m, NotificationTestTypes.NOTICE);
        // a full address that got stored by mistake is masked again; the stored mask stays
        owner.update("update delivery set address_masked = 'dina@example.com' where notification_id = ? and channel = 'EMAIL'", id);
        String json = w.api.get(w.admin, LOG + "/" + id).andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Notice for C-303"))
                .andExpect(jsonPath("$.recipientName").value("Dina Detail")).andExpect(jsonPath("$.deliveries[0].channel").value("IN_APP"))
                .andExpect(jsonPath("$.deliveries[0].body").exists())
                .andExpect(jsonPath("$.deliveries[?(@.channel=='EMAIL')].addressMasked").value("d***@example.com"))
                .andExpect(jsonPath("$.deliveries[?(@.channel=='EMAIL')].title").value("Notice for C-303"))
                .andExpect(jsonPath("$.deliveries[?(@.channel=='EMAIL')].attempts[0].result").value("ACCEPTED"))
                .andExpect(jsonPath("$.deliveries[?(@.channel=='PUSH')].status").value("SENT")).andReturn().getResponse().getContentAsString();
        assertThat(json).doesNotContain("dina@example.com").doesNotContainIgnoringCase("token").doesNotContain("pushToken");
        owner.update("update delivery set address_masked = 'x***@mail.test' where notification_id = ? and channel = 'EMAIL'", id);
        w.api.get(w.admin, LOG + "/" + id).andExpect(jsonPath("$.deliveries[?(@.channel=='EMAIL')].addressMasked").value("x***@mail.test"));
        // a code of a secret type is shown as dots even if a text kept it
        owner.update("update notification set type = 'EMAIL_CONFIRMATION_CODE', category = 'ACCOUNT' where id = ?", id);
        owner.update("update delivery set body = 'Your code is 482913. It is valid for 15 minutes.' where notification_id = ? and channel = 'EMAIL'", id);
        String secret = w.api.get(w.admin, LOG + "/" + id).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(secret).doesNotContain("482913").contains("Your code is ••••••.");
        // older than 90 days: gone from the list and 404
        owner.update("update notification set created_at = now() - interval '91 days' where id = ?", id);
        w.api.get(w.admin, LOG + "/" + id).andExpect(status().isNotFound());
        w.api.get(w.admin, LOG).andExpect(jsonPath("$.totalItems").value(0));
        // another society cannot see it, and an unknown id is 404 as well
        NotificationWorld other = new NotificationWorld(login, mvc);
        owner.update("update notification set created_at = now() where id = ?", id);
        other.api.get(other.admin, LOG + "/" + id).andExpect(status().isNotFound());
        other.api.get(other.admin, LOG).andExpect(jsonPath("$.totalItems").value(0));
        other.api.get(other.admin, LOG + "/" + UUID.randomUUID()).andExpect(status().isNotFound());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(LOG)).andExpect(status().isUnauthorized());
    }
}
