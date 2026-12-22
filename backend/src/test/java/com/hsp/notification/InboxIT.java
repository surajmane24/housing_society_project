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
import com.hsp.flat.entity.LinkRelation;
import com.hsp.notification.api.NotificationReadState;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Source;
import com.hsp.notification.api.SourceKinds;
import com.hsp.notification.api.Value;
import com.hsp.people.entity.Member;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/** US-4 (AC-4.1, AC-4.3 to AC-4.8), N1 to N5, BR-17: the caller's own inbox only. */
class InboxIT extends AbstractIntegrationTest {

    @Autowired TestLogin login;
    @Autowired MockMvc mvc;
    @Autowired NotificationService notifications;
    @Autowired NotificationTestSupport nts;
    @Autowired NotificationReadState readState;
    @Autowired TransactionTemplate tx;
    final JdbcTemplate owner = OwnerJdbc.template();

    private void inboxOnly(UUID society, String key, RecipientRule rule, UUID flat, Source source) {
        SocietyContext.runAs(society, () -> tx.execute(s -> {
            NotificationRequest.Builder b = NotificationRequest.of(NotificationTestTypes.INBOX_ONLY).key(key).recipients(rule)
                    .value("flat", Value.text(key));
            if (flat != null) {
                b.flat(flat);
            }
            if (source != null) {
                b.source(source);
            }
            return notifications.request(b.build());
        }));
    }

    private static String idOf(FlatApi api, LoggedIn who, String path, int index) throws Exception {
        return FlatApi.read(api.get(who, path), "$.items[" + index + "].id");
    }

    /** AC-4.1: newest first, 20 per page, total; AC-4.2 (API): exact unread count. */
    @Test
    void newestFirstTwentyPerPage() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Pia Pages", Role.OWNER);
        for (int i = 0; i < 25; i++) {
            inboxOnly(w.society, "page-" + i, RecipientRule.persons(m.getId()), null, null);
            nts.process(w.society);
        }
        LoggedIn me = w.as(m);
        w.api.get(me, "/api/v1/me/inbox-items").andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(25))
                .andExpect(jsonPath("$.size").value(20)).andExpect(jsonPath("$.items.length()").value(20))
                .andExpect(jsonPath("$.items[0].title").value("Inbox only for page-24")).andExpect(jsonPath("$.items[0].read").value(false))
                .andExpect(jsonPath("$.items[0].bodyStart").value("Only in the inbox: page-24"))
                .andExpect(jsonPath("$.items[19].title").value("Inbox only for page-5"));
        w.api.get(me, "/api/v1/me/inbox-items?page=1").andExpect(jsonPath("$.items.length()").value(5))
                .andExpect(jsonPath("$.items[4].title").value("Inbox only for page-0"));
        w.api.get(me, "/api/v1/me/inbox-items/unread-count").andExpect(status().isOk()).andExpect(jsonPath("$.count").value(25));
        w.api.get(me, "/api/v1/me/inbox-items?sort=title,asc").andExpect(status().isBadRequest());
    }

    /** AC-4.3: opening (N3) has no side effect; marking read (N4) sets the time once. */
    @Test
    void openingMarksRead() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Ravi Read", Role.OWNER);
        inboxOnly(w.society, "read-1", RecipientRule.persons(m.getId()), null, null);
        nts.process(w.society);
        LoggedIn me = w.as(m);
        String id = idOf(w.api, me, "/api/v1/me/inbox-items", 0);
        w.api.get(me, "/api/v1/me/inbox-items/" + id).andExpect(status().isOk()).andExpect(jsonPath("$.read").value(false))
                .andExpect(jsonPath("$.body").value("Only in the inbox: read-1")).andExpect(jsonPath("$.source").doesNotExist());
        String readAt = FlatApi.read(w.api.post(me, "/api/v1/me/inbox-items/" + id + "/read", "").andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true)), "$.readAt");
        assertThat(readAt).isNotNull();
        w.api.post(me, "/api/v1/me/inbox-items/" + id + "/read", "").andExpect(jsonPath("$.readAt").value(readAt));
        w.api.get(me, "/api/v1/me/inbox-items/unread-count").andExpect(jsonPath("$.count").value(0));
    }

    /** AC-4.4: read-all changes only the caller's visible unread items. */
    @Test
    void markAllRead() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Ana All", Role.OWNER);
        Member other = w.person("Otto Other", Role.OWNER);
        for (int i = 0; i < 3; i++) {
            inboxOnly(w.society, "all-" + i, RecipientRule.persons(m.getId(), other.getId()), null, null);
        }
        nts.process(w.society);
        LoggedIn me = w.as(m);
        w.api.post(me, "/api/v1/me/inbox-items/" + idOf(w.api, me, "/api/v1/me/inbox-items", 0) + "/read", "").andExpect(status().isOk());
        w.api.post(me, "/api/v1/me/inbox-items/read-all", "").andExpect(status().isOk()).andExpect(jsonPath("$.count").value(2));
        w.api.get(me, "/api/v1/me/inbox-items/unread-count").andExpect(jsonPath("$.count").value(0));
        w.api.get(w.as(other), "/api/v1/me/inbox-items/unread-count").andExpect(jsonPath("$.count").value(3));
    }

    /** AC-4.5: unread only and Category filters; an unknown Category is a bad request. */
    @Test
    void unreadOnlyAndCategory() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Uma Unread", Role.OWNER);
        inboxOnly(w.society, "f-1", RecipientRule.persons(m.getId()), null, null);
        nts.process(w.society);
        inboxOnly(w.society, "f-2", RecipientRule.persons(m.getId()), null, null);
        nts.process(w.society);
        LoggedIn me = w.as(m);
        w.api.post(me, "/api/v1/me/inbox-items/" + idOf(w.api, me, "/api/v1/me/inbox-items", 0) + "/read", "").andExpect(status().isOk());
        w.api.get(me, "/api/v1/me/inbox-items?unreadOnly=true").andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].title").value("Inbox only for f-1"));
        w.api.get(me, "/api/v1/me/inbox-items?category=" + NotificationTestTypes.CATEGORY).andExpect(jsonPath("$.totalItems").value(2));
        w.api.get(me, "/api/v1/me/inbox-items?category=ACCOUNT").andExpect(jsonPath("$.totalItems").value(0));
        w.api.get(me, "/api/v1/me/inbox-items?category=NO_SUCH").andExpect(status().isBadRequest());
        w.api.get(me, "/api/v1/me/inbox-items?category=bad%20one").andExpect(status().isBadRequest());
    }

    /** AC-4.6 (API): a Source without an access bean is never available; the item still opens. */
    @Test
    void aSourceWithoutAccessIsNotAvailable() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Sam Source", Role.OWNER);
        UUID payment = UUID.randomUUID();
        inboxOnly(w.society, "src-1", RecipientRule.persons(m.getId()), null, Source.of(SourceKinds.PAYMENT, payment));
        nts.process(w.society);
        LoggedIn me = w.as(m);
        String id = idOf(w.api, me, "/api/v1/me/inbox-items", 0);
        w.api.get(me, "/api/v1/me/inbox-items/" + id).andExpect(jsonPath("$.source.kind").value("PAYMENT"))
                .andExpect(jsonPath("$.source.id").value(payment.toString())).andExpect(jsonPath("$.source.available").value(false));
        // read receipts (F-008): counts only
        assertThat(SocietyContext.runAs(w.society, () -> readState.counts(Source.of(SourceKinds.PAYMENT, payment))))
                .isEqualTo(new NotificationReadState.ReadCounts(0, 1));
        w.api.post(me, "/api/v1/me/inbox-items/" + id + "/read", "").andExpect(status().isOk());
        assertThat(SocietyContext.runAs(w.society, () -> readState.counts(Source.of(SourceKinds.PAYMENT, payment))))
                .isEqualTo(new NotificationReadState.ReadCounts(1, 0));
    }

    /** AC-4.7, BR-17: items of a flat the person no longer has a link to are hidden (list, count, item, read-all). */
    @Test
    void itemsOfAnEndedLinkAreHidden() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        UUID flat = w.flat("701");
        Member m = w.person("Sold Seller", Role.OWNER);
        w.owner(flat, m);
        inboxOnly(w.society, "flat-1", RecipientRule.flatResidents(flat, LinkRelation.OWNER), flat, null);
        inboxOnly(w.society, "noflat-1", RecipientRule.persons(m.getId()), null, null);
        nts.process(w.society);
        LoggedIn me = w.as(m);
        w.api.get(me, "/api/v1/me/inbox-items").andExpect(jsonPath("$.totalItems").value(2));
        String flatItem = owner.queryForObject("select id::text from inbox_item where recipient_member_id = ? and flat_id = ?", String.class,
                m.getId(), flat);
        w.api.get(me, "/api/v1/me/inbox-items/" + flatItem).andExpect(status().isOk()).andExpect(jsonPath("$.flatLabel").exists());
        w.endLinks(flat, m);
        w.api.get(me, "/api/v1/me/inbox-items").andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].title").value("Inbox only for noflat-1"));
        w.api.get(me, "/api/v1/me/inbox-items/unread-count").andExpect(jsonPath("$.count").value(1));
        w.api.get(me, "/api/v1/me/inbox-items/" + flatItem).andExpect(status().isNotFound());
        w.api.post(me, "/api/v1/me/inbox-items/" + flatItem + "/read", "").andExpect(status().isNotFound());
        w.api.post(me, "/api/v1/me/inbox-items/read-all", "").andExpect(jsonPath("$.count").value(1));
        assertThat(owner.queryForObject("select read_at from inbox_item where id = ?::uuid", Object.class, flatItem)).isNull();
    }

    /** AC-4.8: another person's item is 404, also for the committee and for another society; there is no way to read another inbox. */
    @Test
    void anotherPersonsItemIsNotFoundAlsoForTheCommittee() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Pri Private", Role.OWNER);
        inboxOnly(w.society, "private-1", RecipientRule.persons(m.getId()), null, null);
        nts.process(w.society);
        String id = idOf(w.api, w.as(m), "/api/v1/me/inbox-items", 0);
        Member treasurer = w.person("Tia Treasurer", Role.TREASURER);
        for (LoggedIn who : List.of(w.admin, w.as(treasurer), login.active(java.util.Set.of(Role.SOCIETY_ADMIN)))) {
            w.api.get(who, "/api/v1/me/inbox-items/" + id).andExpect(status().isNotFound());
            w.api.post(who, "/api/v1/me/inbox-items/" + id + "/read", "").andExpect(status().isNotFound());
            w.api.get(who, "/api/v1/me/inbox-items").andExpect(jsonPath("$.totalItems").value(0));
        }
        assertThat(owner.queryForObject("select read_at from inbox_item where id = ?::uuid", Object.class, id)).isNull();
    }
}
