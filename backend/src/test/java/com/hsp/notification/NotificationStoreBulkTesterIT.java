package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.Priority;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Source;
import com.hsp.notification.api.Value;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * TESTER (F-010 slice E round): the slice A change of dev notes 11.3 no. 10, {@code NotificationStore.insertAll} as one
 * {@code insert ... select from unnest(...) on conflict do nothing} per 1,000 rows. Checks: the same conflict rule as the single insert;
 * the returned count is exactly the number of new rows; duplicates inside one call (same chunk and different chunks) and across calls;
 * the chunk boundaries 999 / 1,000 / 1,001 / 2,001; every column written as the single insert writes it (timestamps to the microsecond,
 * null columns, hostile text in keys and Values); two parallel callers with overlapping keys; and nothing lost or doubled when the
 * requests are processed.
 */
class NotificationStoreBulkTesterIT extends AbstractIntegrationTest {

    @Autowired TestLogin login;
    @Autowired NotificationService notifications;
    @Autowired NotificationTestSupport nts;
    @Autowired TransactionTemplate tx;
    final JdbcTemplate owner = OwnerJdbc.template();

    private NotificationRequest inboxOnly(UUID member, String key) {
        return NotificationRequest.of(NotificationTestTypes.INBOX_ONLY).key(key).recipients(RecipientRule.persons(member)).value("flat", Value.text("Q-" + key)).build();
    }

    private int requestAll(UUID society, List<NotificationRequest> batch) {
        Integer n = SocietyContext.runAs(society, () -> tx.execute(s -> notifications.requestAll(batch)));
        return n == null ? -1 : n;
    }

    private int count(String sql, Object... args) {
        return owner.queryForObject(sql, Integer.class, args);
    }

    private List<NotificationRequest> batch(UUID member, String prefix, int from, int to) {
        List<NotificationRequest> out = new ArrayList<>();
        for (int i = from; i < to; i++) {
            out.add(inboxOnly(member, prefix + i));
        }
        return out;
    }

    /** TC-D10-1: 999, 1,000, 1,001 and 2,001 new rows: the count is exact, every key is stored once, every id is distinct. */
    @Test
    void chunkBoundariesGiveExactCountsAndEveryRowOnce() {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        UUID me = admin.member().getId();
        int total = 0;
        for (int size : new int[] {1, 999, 1000, 1001, 2001}) {
            String prefix = "qa:b" + size + ":";
            assertThat(requestAll(society, batch(me, prefix, 0, size))).as("new rows of a batch of " + size).isEqualTo(size);
            total += size;
            assertThat(count("select count(*) from notification_request where society_id = ? and request_key like ?", society, prefix + "%")).isEqualTo(size);
            assertThat(count("select count(distinct request_key) from notification_request where society_id = ? and request_key like ?", society, prefix + "%")).isEqualTo(size);
            // the same batch again adds nothing and says so
            assertThat(requestAll(society, batch(me, prefix, 0, size))).as("repeat of a batch of " + size).isZero();
        }
        assertThat(count("select count(*) from notification_request where society_id = ?", society)).isEqualTo(total);
        assertThat(count("select count(distinct id) from notification_request where society_id = ?", society)).isEqualTo(total);
        // an empty batch is no statement and no error
        assertThat(requestAll(society, List.of())).isZero();
    }

    /** TC-D10-2: duplicates inside one call, in the same chunk and across the chunk border (row 0 and row 1,000), and overlap with earlier calls. */
    @Test
    void duplicatesInsideOneCallAndAcrossCallsAreCountedOnce() {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        UUID me = admin.member().getId();
        // same chunk: a, a, b -> 2
        assertThat(requestAll(society, List.of(inboxOnly(me, "qa:d:a"), inboxOnly(me, "qa:d:a"), inboxOnly(me, "qa:d:b")))).isEqualTo(2);
        // 1,200 rows, row 0 and row 1,000 (second chunk) have the same key, row 1,199 repeats row 5: 1,198 new
        List<NotificationRequest> big = batch(me, "qa:x:", 0, 1200);
        big.set(1000, inboxOnly(me, "qa:x:0"));
        big.set(1199, inboxOnly(me, "qa:x:5"));
        assertThat(requestAll(society, big)).isEqualTo(1198);
        assertThat(count("select count(*) from notification_request where society_id = ? and request_key like 'qa:x:%'", society)).isEqualTo(1198);
        // overlap with earlier calls: 600 old + 500 new -> 500
        List<NotificationRequest> overlap = batch(me, "qa:x:", 600, 1700);
        assertThat(requestAll(society, overlap)).isEqualTo(1700 - 1200 + 2); // 1200..1699 are new, plus 1000 and 1199 (replaced above)
        assertThat(count("select count(*) from notification_request where society_id = ? and request_key like 'qa:x:%'", society)).isEqualTo(1700);
        // the same key with another type is another request (conflict target is society, type, key: trap 3)
        Integer other = SocietyContext.runAs(society, () -> tx.execute(s -> notifications.requestAll(List.of(NotificationRequest.of(NotificationTestTypes.NOTICE)
                .key("qa:d:a").recipients(RecipientRule.persons(me)).value("flat", Value.text("N")).build()))));
        assertThat(other).isEqualTo(1);
        // the same key in another society is another request
        LoggedIn b = login.active(Set.of(Role.SOCIETY_ADMIN));
        assertThat(requestAll(b.society().getId(), List.of(inboxOnly(b.member().getId(), "qa:d:a")))).isEqualTo(1);
        // the first row of a duplicate pair wins: its Values are stored, not the later one's
        List<NotificationRequest> pair = List.of(
                NotificationRequest.of(NotificationTestTypes.INBOX_ONLY).key("qa:d:first").recipients(RecipientRule.persons(me)).value("flat", Value.text("FIRST")).build(),
                NotificationRequest.of(NotificationTestTypes.INBOX_ONLY).key("qa:d:first").recipients(RecipientRule.persons(me)).value("flat", Value.text("SECOND")).build());
        assertThat(requestAll(society, pair)).isEqualTo(1);
        assertThat(owner.queryForObject("select placeholder_values::text from notification_request where society_id = ? and request_key = 'qa:d:first'", String.class, society))
                .contains("FIRST").doesNotContain("SECOND");
    }

    /**
     * TC-D10-3: a row written by insertAll has the same columns as one written by the single insert: rule, Values, priority, source, flat,
     * requested-by (null and set), not-before to the microsecond (an IST midnight), created-at from the clock, PENDING, version 0. Keys and
     * Values with characters that matter to the array syntax ({@code "}, {@code \}, braces, commas, the word NULL, empty) arrive unchanged.
     */
    @Test
    void everyColumnIsWrittenAsTheSingleInsertWritesIt() {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        UUID me = admin.member().getId();
        UUID src = UUID.randomUUID();
        Instant notBefore = Instant.parse("2027-03-31T18:30:00.123456Z");
        String hostile = "a\"b\\c{d},e NULL ' ; -- \u20B9 1,000.00 {flat} $1 \u0928\u092E\u0938\u094D\u0924\u0947";
        java.util.function.BiFunction<String, UUID, NotificationRequest> make = (key, by) -> {
            NotificationRequest.Builder bld = NotificationRequest.of(NotificationTestTypes.NOTICE).key(key).recipients(RecipientRule.persons(me))
                    .source(Source.of("BILL", src)).priority(Priority.NORMAL).notBefore(notBefore).value("flat", Value.text(hostile));
            if (by != null) {
                bld.requestedBy(by);
            }
            return bld.build();
        };
        Instant before = Instant.now().minusSeconds(5);
        SocietyContext.runAs(society, () -> tx.execute(s -> notifications.request(make.apply("qa:c:single", me))));
        // keys that look like array syntax: the key pattern allows only [A-Za-z0-9:._-], so "NULL" is the risky one
        assertThat(requestAll(society, List.of(make.apply("qa:c:bulk", me), make.apply("NULL", null), make.apply("null", me)))).isEqualTo(3);
        Instant after = Instant.now().plusSeconds(5);
        String cols = "type, priority, source_kind, source_id, flat_id, recipient_rule::text as rule, placeholder_values::text as vals, transient_values, "
                + "not_before, requested_by_member_id, status, version, created_by, updated_by, created_at, updated_at";
        Map<String, Object> single = owner.queryForMap("select " + cols + " from notification_request where society_id = ? and request_key = 'qa:c:single'", society);
        Map<String, Object> bulk = owner.queryForMap("select " + cols + " from notification_request where society_id = ? and request_key = 'qa:c:bulk'", society);
        Map<String, Object> nullKey = owner.queryForMap("select " + cols + " from notification_request where society_id = ? and request_key = 'NULL'", society);
        for (String c : List.of("type", "priority", "source_kind", "source_id", "flat_id", "rule", "vals", "transient_values", "not_before", "requested_by_member_id",
                "status", "version", "created_by", "updated_by")) {
            assertThat(bulk.get(c)).as("column " + c).isEqualTo(single.get(c));
        }
        assertThat(((java.sql.Timestamp) bulk.get("not_before")).toInstant()).isEqualTo(notBefore);
        assertThat(bulk.get("vals").toString()).contains("{flat}").contains("$1").contains("\\\"b\\\\c{d},e NULL");
        Instant created = ((java.sql.Timestamp) bulk.get("created_at")).toInstant();
        assertThat(created).isBetween(before, after);
        assertThat(bulk.get("updated_at")).isEqualTo(bulk.get("created_at"));
        assertThat(nullKey.get("requested_by_member_id")).isNull();
        assertThat(nullKey.get("source_id")).isEqualTo(src);
        assertThat(nullKey.get("flat_id")).isNull();
        assertThat(nullKey.get("vals")).isEqualTo(single.get("vals"));
        assertThat(count("select count(*) from notification_request where society_id = ? and request_key in ('NULL', 'null')", society)).isEqualTo(2);
    }

    /**
     * TC-D10-4 (ten rounds): two transactions write overlapping batches of 1,500 rows at the same time, in the same order (as two servers
     * running the same hook): no error, no lost and no doubled key, and the two counts add up to the number of distinct keys.
     */
    @Test
    void twoParallelCallersWithOverlappingKeysLoseAndDoubleNothing() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        UUID me = admin.member().getId();
        for (int round = 0; round < 10; round++) {
            String prefix = "qa:p" + round + ":";
            List<NotificationRequest> a = batch(me, prefix, 0, 1500);
            List<NotificationRequest> b = batch(me, prefix, 500, 2000);
            CyclicBarrier start = new CyclicBarrier(2);
            java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2); // not the common pool (one thread on CI)
            List<CompletableFuture<Integer>> calls = List.of(a, b).stream().map(part -> CompletableFuture.supplyAsync(() -> {
                try {
                    start.await(10, TimeUnit.SECONDS);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
                return requestAll(society, part);
            }, pool)).toList();
            int sum = 0;
            for (CompletableFuture<Integer> c : calls) {
                sum += c.get(60, TimeUnit.SECONDS);
            }
            pool.shutdown();
            assertThat(sum).as("round " + round + ": new rows of both callers").isEqualTo(2000);
            assertThat(count("select count(*) from notification_request where society_id = ? and request_key like ?", society, prefix + "%")).isEqualTo(2000);
        }
    }

    /** TC-D10-5: 1,001 requests of one batch are processed into exactly 1,001 Inbox items, each once, none lost (the second chunk too). */
    @Test
    void aBatchAcrossTheChunkBorderIsProcessedIntoOneItemPerRequest() {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        UUID me = admin.member().getId();
        assertThat(requestAll(society, batch(me, "qa:w:", 0, 1001))).isEqualTo(1001);
        long end = System.nanoTime() + 120_000_000_000L;
        while (count("select count(*) from notification_request where society_id = ? and status = 'PENDING'", society) > 0 && System.nanoTime() < end) {
            nts.expandOnly(society);
        }
        assertThat(count("select count(*) from notification_request where society_id = ? and status = 'DONE' and recipient_count = 1", society)).isEqualTo(1001);
        assertThat(count("select count(*) from inbox_item where society_id = ? and recipient_member_id = ?", society, me)).isEqualTo(1001);
        assertThat(count("select count(distinct notification_id) from inbox_item where society_id = ? and recipient_member_id = ?", society, me)).isEqualTo(1001);
        assertThat(count("select count(*) from (select r.request_key from inbox_item i join notification n on n.id = i.notification_id "
                + "join notification_request r on r.id = n.request_id where i.society_id = ? group by r.request_key having count(*) > 1) d", society)).isZero();
    }
}
