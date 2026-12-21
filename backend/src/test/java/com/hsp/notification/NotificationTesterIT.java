package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.text.TextRules;
import com.hsp.flat.FlatApi;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Value;
import com.hsp.notification.service.NotificationCleanupJob;
import com.hsp.notification.service.NotificationWorker;
import com.hsp.notification.store.NotificationStore;
import com.hsp.people.entity.Member;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Tester round 1, slice A (04-test-report.md): cases the developer's tests do not cover. No double sends (the same key from parallel
 * transactions, two workers on requests with several Recipients, two workers when a lease has run out), rollback of a batch, an owner
 * who became a tenant of the same flat, hostile Values end to end through every Channel text, boundaries of the two retention periods.
 */
class NotificationTesterIT extends AbstractIntegrationTest {

    @Autowired TestLogin login;
    @Autowired MockMvc mvc;
    @Autowired NotificationService notifications;
    @Autowired NotificationTestSupport nts;
    @Autowired NotificationWorker worker;
    @Autowired NotificationStore store;
    @Autowired NotificationCleanupJob cleanup;
    @Autowired TransactionTemplate tx;
    @Autowired MutableClock clock;
    @Autowired @Qualifier("recordingPushSender") RecordingSender push;
    @Autowired @Qualifier("recordingEmailSender") RecordingSender email;
    final JdbcTemplate owner = OwnerJdbc.template();

    @BeforeEach
    @AfterEach
    void clean() {
        push.reset();
        email.reset();
        clock.reset();
    }

    private static NotificationRequest.Builder notice(String key, String flat, RecipientRule rule) {
        return NotificationRequest.of(NotificationTestTypes.NOTICE).key(key).recipients(rule).value("flat", Value.text(flat))
                .value("amount", Value.omit()).value("when", Value.omit()).value("month", Value.omit()).value("note", Value.omit())
                .value("kind", Value.omit());
    }

    private int count(String sql, Object... args) {
        return owner.queryForObject(sql, Integer.class, args);
    }

    /** AC-1.3: the same key from many transactions at once is one request, one Notification, one Delivery per Channel, one send. */
    @Test
    void sameKeyFromParallelTransactionsIsOneNotification() throws Exception {
        for (int round = 0; round < 5; round++) {
            var admin = login.active(Set.of(Role.SOCIETY_ADMIN));
            UUID society = admin.society().getId();
            UUID me = admin.member().getId();
            String key = "par:" + UUID.randomUUID();
            int threads = 8;
            ExecutorService pool = Executors.newFixedThreadPool(threads);
            CountDownLatch go = new CountDownLatch(1);
            List<Future<Boolean>> results = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                results.add(pool.submit(() -> {
                    go.await();
                    return SocietyContext.runAs(society, () -> tx.execute(s -> notifications.request(notice(key, "P-1", RecipientRule.persons(me)).build())));
                }));
            }
            go.countDown();
            int created = 0;
            for (Future<Boolean> f : results) {
                created += f.get(1, TimeUnit.MINUTES) ? 1 : 0;
            }
            pool.shutdown();
            assertThat(created).as("exactly one caller created the request").isEqualTo(1);
            assertThat(count("select count(*) from notification_request where society_id = ? and request_key = ?", society, key)).isEqualTo(1);
            nts.process(society);
            nts.process(society);
            assertThat(count("select count(*) from notification where recipient_member_id = ?", me)).isEqualTo(1);
            assertThat(count("select count(*) from inbox_item where recipient_member_id = ?", me)).isEqualTo(1);
            assertThat(push.callsFor(me)).hasSize(1);
            push.reset();
        }
    }

    /** AC-8.5: two workers racing on requests that each have three Recipients: one Notification per Recipient and request, one send each. */
    @Test
    void twoWorkersOnRequestsWithSeveralRecipients() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        List<Member> people = List.of(w.person("Rec One", Role.OWNER), w.person("Rec Two", Role.OWNER), w.person("Rec Three", Role.OWNER));
        RecipientRule rule = RecipientRule.persons(people.stream().map(Member::getId).toArray(UUID[]::new));
        int requests = 60;
        List<NotificationRequest> batch = new ArrayList<>();
        for (int i = 0; i < requests; i++) {
            batch.add(notice("multi:" + i, "M-" + i, rule).build());
        }
        SocietyContext.runAs(w.society, () -> tx.execute(s -> notifications.requestAll(batch)));
        push.delay(1);
        ExecutorService pool = Executors.newFixedThreadPool(3);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<?>> done = new ArrayList<>();
        for (int s = 0; s < 3; s++) {
            done.add(pool.submit(() -> {
                go.await();
                while (SocietyContext.runAs(w.society, worker::runFor) > 0) {
                    // keep going as a server loop does
                }
                return null;
            }));
        }
        go.countDown();
        for (Future<?> f : done) {
            f.get(5, TimeUnit.MINUTES);
        }
        pool.shutdown();
        assertThat(count("select count(*) from notification where society_id = ?", w.society)).isEqualTo(requests * 3);
        assertThat(count("select count(*) from (select request_id, recipient_member_id from notification where society_id = ? group by 1, 2 having count(*) > 1) d",
                w.society)).as("no Recipient twice for one request").isZero();
        assertThat(count("select count(*) from inbox_item where society_id = ?", w.society)).isEqualTo(requests * 3);
        assertThat(count("select count(*) from (select notification_id, channel from delivery where society_id = ? group by 1, 2 having count(*) > 1) d",
                w.society)).isZero();
        assertThat(push.callsPerDelivery()).hasSize(requests * 3);
        assertThat(push.callsPerDelivery().values()).allSatisfy(n -> assertThat(n.get()).isEqualTo(1));
    }

    /** AC-8.4, R-1: when a lease has run out, two servers looking at once mark it Interrupted once and never send it. */
    @Test
    void expiredLeaseSeenByTwoServersIsInterruptedOnceAndNeverSent() throws Exception {
        var admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        UUID me = admin.member().getId();
        SocietyContext.runAs(society, () -> tx.execute(s -> notifications.request(notice("lease:1", "L-1", RecipientRule.persons(me)).build())));
        nts.expandOnly(society);
        UUID notification = owner.queryForObject("select id from notification where recipient_member_id = ?", UUID.class, me);
        UUID pushDelivery = owner.queryForObject("select id from delivery where notification_id = ? and channel = 'PUSH'", UUID.class, notification);
        Instant now = clock.instant();
        SocietyContext.runAs(society, () -> tx.execute(s -> store.claimDeliveriesOf(notification, now,
                now.plus(Duration.ofMinutes(2)).truncatedTo(ChronoUnit.MICROS), "server-a")));
        clock.advance(Duration.ofMinutes(10));
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Integer>> done = new ArrayList<>();
        for (int s = 0; s < 2; s++) {
            done.add(pool.submit(() -> {
                go.await();
                return SocietyContext.runAs(society, () -> worker.runFor());
            }));
        }
        go.countDown();
        for (Future<Integer> f : done) {
            f.get(1, TimeUnit.MINUTES);
        }
        pool.shutdown();
        assertThat(owner.queryForMap("select status, reason from delivery where id = ?", pushDelivery)).containsEntry("status", "FAILED")
                .containsEntry("reason", "INTERRUPTED");
        assertThat(nts.attemptsOf(pushDelivery)).as("one attempt, not two").hasSize(1);
        clock.advance(Duration.ofHours(3));
        nts.process(society);
        assertThat(push.calls().stream().filter(m -> m.notificationId().equals(notification))).as("the interrupted push is never sent").isEmpty();
    }

    /** AC-1.2: a rolled-back batch leaves no request and nothing to process, though the same keys can be used again afterwards. */
    @Test
    void rolledBackBatchLeavesNothingAndKeysStayFree() {
        var admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        UUID me = admin.member().getId();
        String key = "rb:" + UUID.randomUUID();
        try {
            SocietyContext.runAs(society, () -> tx.execute(s -> {
                notifications.requestAll(List.of(notice(key + "a", "RB-1", RecipientRule.persons(me)).build(),
                        notice(key + "b", "RB-2", RecipientRule.persons(me)).build()));
                throw new IllegalStateException("the feature change failed");
            }));
        } catch (IllegalStateException expected) {
            // rolled back
        }
        assertThat(count("select count(*) from notification_request where society_id = ? and request_key like ?", society, key + "%")).isZero();
        assertThat(nts.process(society)).isZero();
        assertThat(nts.inboxOf(me)).isEmpty();
        Boolean again = SocietyContext.runAs(society, () -> tx.execute(s -> notifications.request(notice(key + "a", "RB-1", RecipientRule.persons(me)).build())));
        assertThat(again).as("the key was never used").isTrue();
    }

    /**
     * AC-4.7, BR-17, design R-6 as changed by R-6a (Manager ruling 4a; turned round on purpose in T-E0, dev notes 11): an owner whose link
     * ended and who is now a tenant of the same flat has a current link, so the old notices of that flat stay, but the money items
     * (relation-bound Category) of his owner time are hidden; money items made for him as the tenant are shown. A person who ended with no
     * link at all sees nothing of the flat; another flat's items are never shown.
     */
    @Test
    void formerOwnerWhoIsNowTenantOfTheSameFlat() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        UUID flat = w.flat("801");
        UUID other = w.flat("802");
        Member m = w.person("Olga Owner", Role.OWNER);
        w.owner(flat, m);
        notifyFlat(w, flat, "ot-1", "Flat 801 as owner");
        notifyFlat(w, NotificationTestTypes.MONEY_ITEM, flat, "ot-1m", "Flat 801 money as owner");
        notifyFlat(w, other, "ot-2", "Flat 802 of somebody else");
        Member neighbour = w.person("Nina Neighbour", Role.OWNER);
        w.owner(other, neighbour);
        notifyFlat(w, other, "ot-3", "Flat 802 for neighbour");
        nts.process(w.society);
        LoggedIn me = w.as(m);
        w.api.get(me, "/api/v1/me/inbox-items").andExpect(jsonPath("$.totalItems").value(2));
        w.endLinks(flat, m);
        w.api.get(me, "/api/v1/me/inbox-items").andExpect(jsonPath("$.totalItems").value(0));
        w.api.get(me, "/api/v1/me/inbox-items/unread-count").andExpect(jsonPath("$.count").value(0));
        // a different person buys the flat, the former owner becomes the tenant of the same flat
        Member buyer = w.person("Bram Buyer", Role.OWNER);
        w.owner(flat, buyer);
        w.tenant(flat, m, "2026-12-01");
        notifyFlat(w, flat, "ot-4", "Flat 801 as tenant");
        notifyFlat(w, NotificationTestTypes.MONEY_ITEM, flat, "ot-4m", "Flat 801 money as tenant");
        nts.process(w.society);
        // R-6a: the two notices and the tenant-time money item; never the owner-time money item
        String list = w.api.get(me, "/api/v1/me/inbox-items").andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(3))
                .andReturn().getResponse().getContentAsString();
        assertThat(list).contains("Flat 801 money as tenant").doesNotContain("Flat 801 money as owner");
        w.api.get(me, "/api/v1/me/inbox-items/unread-count").andExpect(jsonPath("$.count").value(3));
        // the other flat's items never appear for him
        List<String> titles = owner.queryForList("select title from inbox_item where recipient_member_id = ? and flat_id = ?", String.class, m.getId(), other);
        assertThat(titles).isEmpty();
        // the buyer never sees the items made for the earlier owner (he gets the two of the tenant time, as owner)
        w.api.get(w.as(buyer), "/api/v1/me/inbox-items").andExpect(jsonPath("$.totalItems").value(2));
    }

    private void notifyFlat(NotificationWorld w, UUID flat, String key, String label) {
        notifyFlat(w, NotificationTestTypes.INBOX_ONLY, flat, key, label);
    }

    private void notifyFlat(NotificationWorld w, String type, UUID flat, String key, String label) {
        SocietyContext.runAs(w.society, () -> tx.execute(s -> notifications.request(NotificationRequest.of(type).key(key)
                .recipients(RecipientRule.flatResidents(flat, LinkRelation.OWNER, LinkRelation.TENANT)).flat(flat).value("flat", Value.text(label)).build())));
    }

    /** The caller's id and parameters in the query string cannot open another inbox. */
    @Test
    void noQueryParameterOpensAnotherInbox() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member a = w.person("Alma A", Role.OWNER);
        Member b = w.person("Boris B", Role.OWNER);
        SocietyContext.runAs(w.society, () -> tx.execute(s -> notifications.request(NotificationRequest.of(NotificationTestTypes.INBOX_ONLY).key("q:1")
                .recipients(RecipientRule.persons(a.getId())).value("flat", Value.text("Q")).build())));
        nts.process(w.society);
        LoggedIn bob = w.as(b);
        w.api.get(bob, "/api/v1/me/inbox-items?memberId=" + a.getId() + "&recipientMemberId=" + a.getId()).andExpect(jsonPath("$.totalItems").value(0));
        w.api.get(bob, "/api/v1/me/inbox-items/unread-count?memberId=" + a.getId()).andExpect(jsonPath("$.count").value(0));
        w.api.post(bob, "/api/v1/me/inbox-items/read-all?memberId=" + a.getId(), "").andExpect(jsonPath("$.count").value(0));
        assertThat(count("select count(*) from inbox_item where recipient_member_id = ? and read_at is not null", a.getId())).isZero();
    }

    private static List<String> hostileInputs() throws Exception {
        JsonNode data = JsonMapper.builder().build().readTree(Files.readString(Path.of("../packages/shared/test-fixtures/safe-text.json")));
        List<String> out = new ArrayList<>();
        data.get("safe").valueStream().forEach(n -> out.add(n.get("input").asString()));
        data.get("unsafe").valueStream().forEach(n -> out.add(n.get("input").asString()));
        data.get("allowLineBreaks").get("safe").valueStream().forEach(n -> out.add(n.asString()));
        data.get("allowLineBreaks").get("unsafe").valueStream().forEach(n -> out.add(n.asString()));
        out.addAll(List.of("line one\nline two", "a\r\nBcc: attacker@example.com", "$1 ${x} \\1 {flat} {note} {missing} %s %1$s", "\u202Egnirts\u202C", "x\u2028y\u2029z\u0085w"));
        return out;
    }

    /**
     * AC-3.1, AC-3.2, AC-3.6, AC-3.5: every hostile Value, in a one-line field and in a multi-line field, comes out as safe text in the Inbox
     * item, the push text and the e-mail subject and body; one-line texts have no line break; Pattern characters are kept as plain text.
     */
    @Test
    void hostileValuesAreSafeInEveryChannelText() throws Exception {
        var admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        UUID me = admin.member().getId();
        owner.update("update person set email = 'hostile@example.com', email_confirmed_at = now() where id = ?", admin.person().getId());
        List<String> inputs = hostileInputs();
        int i = 0;
        for (String input : inputs) {
            String key = "hostile:" + i++;
            SocietyContext.runAs(society, () -> tx.execute(s -> notifications.request(NotificationRequest.of(NotificationTestTypes.NOTICE).key(key)
                    .recipients(RecipientRule.persons(me)).value("flat", Value.text(input)).value("amount", Value.omit()).value("when", Value.omit())
                    .value("month", Value.omit()).value("note", Value.multiLineText(input)).value("kind", Value.omit()).build())));
        }
        nts.process(society);
        assertThat(count("select count(*) from notification_request where society_id = ? and status = 'DONE'", society)).isEqualTo(inputs.size());
        List<Map<String, Object>> texts = owner.queryForList("select 'INBOX' c, title, body from inbox_item where recipient_member_id = ? union all "
                + "select channel, title, body from delivery where recipient_member_id = ?", me, me);
        assertThat(texts).hasSize(inputs.size() * 3);
        for (Map<String, Object> t : texts) {
            String title = String.valueOf(t.get("title"));
            String body = String.valueOf(t.get("body"));
            assertThat(TextRules.isSafe(title)).as("title of %s: %s", t.get("c"), title).isTrue();
            assertThat(title).doesNotContain("\n", "\r", "\u2028", "\u2029", "\u0085");
            assertThat(TextRules.isSafe(body, true)).as("body of %s", t.get("c")).isTrue();
            if (t.get("c").equals("PUSH")) {
                assertThat(body).as("push text is one line").doesNotContain("\n", "\r");
                assertThat(body.length()).isLessThanOrEqualTo(240);
                assertThat(title.length()).isLessThanOrEqualTo(65);
            }
        }
        // Pattern characters stay plain text, never an instruction (title "Notice for {flat}" with flat = the input)
        String patternKey = "hostile:" + (inputs.size() - 3);
        String patternTitle = owner.queryForObject("select i.title from inbox_item i join notification n on n.id = i.notification_id join notification_request r "
                + "on r.id = n.request_id where r.society_id = ? and r.request_key = ?", String.class, society, patternKey);
        assertThat(patternTitle).isEqualTo("Notice for $1 ${x} \\1 {flat} {note} {missing} %s %1$s");
        // an e-mail subject made from a Value with a line break stays one line and cannot add a header
        String subjectKey = "hostile:" + (inputs.size() - 4);
        String subject = owner.queryForObject("select d.title from delivery d join notification n on n.id = d.notification_id join notification_request r "
                + "on r.id = n.request_id where r.society_id = ? and r.request_key = ? and d.channel = 'EMAIL'", String.class, society, subjectKey);
        assertThat(subject).doesNotContain("\n", "\r");
        assertThat(subject).contains("Bcc: attacker@example.com").as("text is kept, only the line break is gone");
    }

    /**
     * AC-3.1 names NUL: it must be removed, never break the feature. BUG-1 (Major): a NUL in a Value reaches the jsonb column of the request
     * (`placeholder_values`), PostgreSQL refuses it and the exception aborts the caller's transaction. Switch on when BUG-1 is fixed.
     */
    @Test
    void nulInAValueMustNotBreakTheCallersTransaction() {
        var admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        UUID me = admin.member().getId();
        for (String input : List.of("Asha\u0000Patil", "A\u0000\nB")) {
            String key = "nul:" + input.length();
            SocietyContext.runAs(society, () -> tx.execute(s -> notifications.request(notice(key, input, RecipientRule.persons(me)).build())));
        }
        nts.process(society);
        assertThat(nts.inboxOf(me)).extracting(i -> i.get("title")).contains("Notice for AshaPatil");
    }

    /**
     * BUG-1 rework: a NUL also in {@code requestAll} (batch insert) and in a multi-line Value; the request is stored, the transaction commits,
     * the stored Values hold no NUL, and every text column the worker writes (inbox item, Notification, Deliveries) is safe text.
     */
    @Test
    void nulInABatchIsStoredAndEveryWrittenTextIsSafe() {
        var admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        UUID me = admin.member().getId();
        owner.update("update person set email = 'nul@example.com', email_confirmed_at = now() where id = ?", admin.person().getId());
        List<NotificationRequest> batch = List.of(
                notice("nulb:1", "Asha\u0000Patil", RecipientRule.persons(me)).value("note", Value.multiLineText("l1\u0000\nl2\u0000")).build(),
                notice("nulb:2", "\u0000", RecipientRule.persons(me)).build());
        Integer created = SocietyContext.runAs(society, () -> tx.execute(s -> notifications.requestAll(batch)));
        assertThat(created).isEqualTo(2);
        assertThat(count("select count(*) from notification_request where society_id = ? and request_key like 'nulb:%'", society)).isEqualTo(2);
        assertThat(count("select count(*) from notification_request where society_id = ? and placeholder_values::text like '%\\u0000%'", society)).isZero();
        nts.process(society);
        assertThat(count("select count(*) from notification_request where society_id = ? and request_key like 'nulb:%' and status = 'DONE'", society)).isEqualTo(2);
        for (Map<String, Object> t : owner.queryForList("select title, body from inbox_item where recipient_member_id = ? union all "
                + "select title, body from delivery where recipient_member_id = ?", me, me)) {
            assertThat(TextRules.isSafe(String.valueOf(t.get("title")))).isTrue();
            assertThat(TextRules.isSafe(String.valueOf(t.get("body")), true)).isTrue();
        }
        assertThat(nts.inboxOf(me)).extracting(i -> i.get("title")).contains("Notice for AshaPatil");
    }

    /**
     * Tester round 2 (BUG-1 re-check): the NUL is stored as U+0001, so U+0001 must never be seen by anybody: not in the inbox API (list and
     * one item), not in the push and e-mail texts the senders receive, not in any column the worker writes, and not in the log (AC-3.5: the
     * warning names the placeholder, never the text). The caller's transaction commits (request and requestAll in one transaction).
     * A U+0001 sent by the caller is treated the same way.
     */
    @Test
    void storedMarkerOfANulIsNeverSeenInAnyOutput() throws Exception {
        var admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        UUID me = admin.member().getId();
        owner.update("update person set email = 'nul2@example.com', email_confirmed_at = now() where id = ?", admin.person().getId());
        NotificationWorld w = new NotificationWorld(login, mvc);
        ch.qos.logback.classic.Logger logger = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger("com.hsp");
        ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent> logs = new ch.qos.logback.core.read.ListAppender<>();
        logs.start();
        logger.addAppender(logs);
        try {
            String secretText = "NulSecretName";
            Boolean committed = SocietyContext.runAs(society, () -> tx.execute(s -> {
                notifications.request(notice("nul2:single", secretText + "\u0000X\u0001Y", RecipientRule.persons(me))
                        .value("note", Value.multiLineText("a\u0000\nb\u0001")).build());
                notifications.requestAll(List.of(notice("nul2:batch", secretText + "\u0000Z", RecipientRule.persons(me)).build()));
                return true;
            }));
            assertThat(committed).isTrue();
            assertThat(count("select count(*) from notification_request where society_id = ? and request_key like 'nul2:%'", society)).isEqualTo(2);
            nts.process(society);
            assertThat(count("select count(*) from notification_request where society_id = ? and request_key like 'nul2:%' and status = 'DONE'", society))
                    .isEqualTo(2);
            String list = w.api.get(admin, "/api/v1/me/inbox-items").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertThat(list).contains("NulSecretNameXY", "NulSecretNameZ");
            assertThat(list.chars().filter(c -> c < 0x20 || c == 0x7f)).as("control characters in the inbox JSON").isEmpty();
            assertThat(list).doesNotContain("\\u0001", "\\u0000");
            String itemId = FlatApi.read(w.api.get(admin, "/api/v1/me/inbox-items"), "$.items[0].id");
            String detail = w.api.get(admin, "/api/v1/me/inbox-items/" + itemId).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertThat(detail.chars().filter(c -> c < 0x20 || c == 0x7f)).as("control characters in the item JSON").isEmpty();
            assertThat(detail).doesNotContain("\\u0001", "\\u0000");
            for (RecordingSender sender : List.of(push, email)) {
                assertThat(sender.callsFor(me)).hasSize(2);
                sender.callsFor(me).forEach(m -> {
                    assertThat(TextRules.isSafe(m.title())).as("%s title", m.channel()).isTrue();
                    assertThat(TextRules.isSafe(m.body(), true)).as("%s body", m.channel()).isTrue();
                    assertThat(m.title() + m.body()).doesNotContain("\u0000", "\u0001");
                });
            }
            for (Map<String, Object> t : owner.queryForList("select title, body from inbox_item where recipient_member_id = ? union all "
                    + "select title, body from delivery where recipient_member_id = ?", me, me)) {
                assertThat(String.valueOf(t.get("title")) + t.get("body")).doesNotContain("\u0000", "\u0001");
            }
            assertThat(logs.list).anyMatch(e -> e.getFormattedMessage().contains("had characters that were removed"));
            assertThat(logs.list).noneMatch(e -> e.getFormattedMessage().contains(secretText));
        } finally {
            logger.detachAppender(logs);
        }
    }

    /** AC-4.10, AC-13.5: boundaries. A log row of 89 days stays, one of 91 days goes; an item of 11 months stays and one of 13 months goes, in every society. */
    @Test
    void retentionBoundariesAcrossSocieties() {
        List<UUID> societies = new ArrayList<>();
        for (int s = 0; s < 2; s++) {
            var admin = login.active(Set.of(Role.SOCIETY_ADMIN));
            UUID society = admin.society().getId();
            societies.add(society);
            for (String k : List.of("b89", "b91")) {
                SocietyContext.runAs(society, () -> tx.execute(x -> notifications.request(notice("ret:" + k, "RT-" + k,
                        RecipientRule.persons(admin.member().getId())).build())));
            }
            nts.process(society);
            owner.update("update notification_request set created_at = now() - interval '89 days' where society_id = ? and request_key = 'ret:b89'", society);
            owner.update("update notification_request set created_at = now() - interval '91 days' where society_id = ? and request_key = 'ret:b91'", society);
            owner.update("update inbox_item set created_at = now() - interval '11 months' where society_id = ? and title like '%b89'", society);
            owner.update("update inbox_item set created_at = now() - interval '13 months' where society_id = ? and title like '%b91'", society);
        }
        cleanup.run();
        for (UUID society : societies) {
            assertThat(count("select count(*) from notification_request where society_id = ? and request_key = 'ret:b89'", society)).isEqualTo(1);
            assertThat(count("select count(*) from notification_request where society_id = ? and request_key = 'ret:b91'", society)).isZero();
            assertThat(count("select count(*) from inbox_item where society_id = ? and title like '%b89'", society)).isEqualTo(1);
            assertThat(count("select count(*) from inbox_item where society_id = ? and title like '%b91'", society)).isZero();
        }
    }

    /** Several societies at once: one worker round serves every society with work, a society's items stay in its own inbox. */
    @Test
    void oneWorkerRoundServesSeveralSocietiesWithoutMixingThem() throws Exception {
        List<LoggedIn> admins = new ArrayList<>();
        for (int s = 0; s < 6; s++) {
            var admin = login.active(Set.of(Role.SOCIETY_ADMIN));
            admins.add(admin);
            for (int r = 0; r < 10; r++) {
                int n = r;
                SocietyContext.runAs(admin.society().getId(), () -> tx.execute(x -> notifications.request(notice("multi-soc:" + n, "S-" + n,
                        RecipientRule.persons(admin.member().getId())).build())));
            }
        }
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<?>> done = new ArrayList<>();
        for (int s = 0; s < 2; s++) {
            done.add(pool.submit(() -> {
                go.await();
                return worker.runOnce();
            }));
        }
        go.countDown();
        for (Future<?> f : done) {
            f.get(5, TimeUnit.MINUTES);
        }
        pool.shutdown();
        for (LoggedIn a : admins) {
            UUID society = a.society().getId();
            assertThat(count("select count(*) from notification where society_id = ?", society)).isEqualTo(10);
            assertThat(count("select count(*) from inbox_item where society_id = ? and recipient_member_id = ?", society, a.member().getId())).isEqualTo(10);
            assertThat(count("select count(*) from notification where society_id = ? and recipient_member_id <> ?", society, a.member().getId())).isZero();
            assertThat(count("select count(*) from notification_request where society_id = ? and status <> 'DONE'", society)).isZero();
        }
        assertThat(push.callsPerDelivery().values()).allSatisfy(n -> assertThat(n.get()).isEqualTo(1));
    }
}
