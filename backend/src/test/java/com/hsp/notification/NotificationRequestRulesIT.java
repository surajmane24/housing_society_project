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
import com.hsp.flat.entity.LinkRelation;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Value;
import com.hsp.notification.store.NotificationStore;
import com.hsp.people.entity.Member;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Slice E, T-E0 (Manager rulings 4a, 4b, 4e of the slice A review): R-6a (relation-bound items follow the person's current relation to
 * the flat, nothing is deleted), UNKNOWN_TYPE (stays PENDING with a growing wait, FAILED after 24 h, the worker does not spin) and
 * OBS-2 (a DONE request keeps no Values, PENDING and FAILED keep them).
 */
@ExtendWith(OutputCaptureExtension.class)
class NotificationRequestRulesIT extends AbstractIntegrationTest {

    @Autowired TestLogin login;
    @Autowired MockMvc mvc;
    @Autowired NotificationService notifications;
    @Autowired NotificationTestSupport nts;
    @Autowired NotificationStore store;
    @Autowired TransactionTemplate tx;
    final JdbcTemplate owner = OwnerJdbc.template();

    private void send(NotificationWorld w, String type, String key, UUID flat, RecipientRule rule, String label) {
        SocietyContext.runAs(w.society, () -> tx.execute(s -> notifications.request(NotificationRequest.of(type).key(key).recipients(rule).flat(flat)
                .value("flat", Value.text(label)).build())));
    }

    private static RecipientRule residents(UUID flat) {
        return RecipientRule.flatResidents(flat, LinkRelation.OWNER, LinkRelation.TENANT, LinkRelation.FAMILY);
    }

    private String inbox(LoggedIn who) throws Exception {
        return new com.hsp.flat.FlatApi(mvc).get(who, "/api/v1/me/inbox-items").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    // ---------------------------------------------------------------- R-6a

    /** The relations a person was selected by are stored with the Notification and the Inbox item; a rule that names persons stores none. */
    @Test
    void theSelectingRelationsAreStored() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        UUID flat = w.flat("RB-1");
        Member o = w.person("Rel Owner", Role.OWNER);
        Member t = w.person("Rel Tenant", Role.TENANT);
        Member f = w.person("Rel Family", Role.FAMILY_MEMBER);
        w.owner(flat, o);
        w.tenant(flat, t, "2026-01-01");
        w.family(flat, f);
        send(w, NotificationTestTypes.MONEY_ITEM, "rb:stored", flat, residents(flat), "RB-1");
        send(w, NotificationTestTypes.MONEY_ITEM, "rb:persons", flat, RecipientRule.persons(o.getId()), "RB-1 persons");
        nts.process(w.society);
        for (String table : new String[] {"notification", "inbox_item"}) {
            assertThat(owner.queryForObject("select audience_relations from " + table + " where recipient_member_id = ? and title like '%RB-1'", String.class,
                    o.getId())).as(table).isEqualTo("OWNER");
            assertThat(owner.queryForObject("select audience_relations from " + table + " where recipient_member_id = ?", String.class, t.getId())).isEqualTo("TENANT");
            assertThat(owner.queryForObject("select audience_relations from " + table + " where recipient_member_id = ?", String.class, f.getId())).isEqualTo("FAMILY");
            assertThat(owner.queryForObject("select audience_relations from " + table + " where recipient_member_id = ? and title like '%persons'", String.class,
                    o.getId())).as("a rule that names persons: any link").isEmpty();
        }
    }

    /**
     * R-6a on N1 to N5: an owner who sold and stays in the flat as a family member keeps the notices (BR-17) but not the money items of his
     * owner time, in the list, the count, the item, "read" and "read all"; read-all leaves the hidden item unread. When the owner link
     * returns, the item is back (nothing was deleted). A money item that named him as a person (no relation) stays with any link.
     */
    @Test
    void relationBoundItemsFollowTheCurrentRelationOnEveryInboxEndpoint() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        UUID flat = w.flat("RB-2");
        Member m = w.person("Sold But Stays", Role.OWNER);
        w.owner(flat, m);
        send(w, NotificationTestTypes.MONEY_ITEM, "rb2:money", flat, residents(flat), "OWNER-TIME MONEY");
        send(w, NotificationTestTypes.INBOX_ONLY, "rb2:notice", flat, residents(flat), "OWNER-TIME NOTICE");
        send(w, NotificationTestTypes.MONEY_ITEM, "rb2:named", flat, RecipientRule.persons(m.getId()), "NAMED MONEY");
        nts.process(w.society);
        UUID money = (UUID) owner.queryForObject("select id from inbox_item where recipient_member_id = ? and title like '%OWNER-TIME MONEY'", UUID.class, m.getId());
        LoggedIn me = w.as(m);
        assertThat(inbox(me)).contains("OWNER-TIME MONEY", "OWNER-TIME NOTICE", "NAMED MONEY");

        // he sells; the new owner keeps him in the flat as a family member
        w.endLinks(flat, m);
        Member buyer = w.person("New Owner", Role.OWNER);
        w.owner(flat, buyer);
        w.family(flat, m);
        me = w.as(m);
        String list = inbox(me);
        assertThat(list).contains("OWNER-TIME NOTICE", "NAMED MONEY").doesNotContain("OWNER-TIME MONEY");
        w.api.get(me, "/api/v1/me/inbox-items/unread-count").andExpect(jsonPath("$.count").value(2));
        w.api.get(me, "/api/v1/me/inbox-items/" + money).andExpect(status().isNotFound());
        w.api.post(me, "/api/v1/me/inbox-items/" + money + "/read", "").andExpect(status().isNotFound());
        w.api.post(me, "/api/v1/me/inbox-items/read-all", "").andExpect(status().isOk()).andExpect(jsonPath("$.count").value(2));
        assertThat(owner.queryForObject("select read_at from inbox_item where id = ?", Timestamp.class, money)).as("hidden: not touched by read-all").isNull();
        assertThat(owner.queryForObject("select count(*) from inbox_item where recipient_member_id = ?", Integer.class, m.getId())).as("nothing deleted").isEqualTo(3);

        // an owner link comes back (he leaves the household and the buyer adds him as a co-owner): the item is visible again, still unread
        owner.update("update flat_link set moved_out_on = coalesce(moved_in_on, current_date), end_reason = 'LEFT' where flat_id = ? and member_id = ? and moved_out_on is null",
                flat, m.getId());
        w.owner(flat, m);
        me = w.as(m);
        assertThat(inbox(me)).contains("OWNER-TIME MONEY");
        w.api.get(me, "/api/v1/me/inbox-items/unread-count").andExpect(jsonPath("$.count").value(1));
        w.api.get(me, "/api/v1/me/inbox-items/" + money).andExpect(status().isOk()).andExpect(jsonPath("$.read").value(false));
    }

    /** A tenant who becomes the owner of the same flat (he buys it) keeps his tenant-time money items only while a tenant link exists. */
    @Test
    void aTenantWhoBuysTheFlatNoLongerSeesHisTenantTimeMoneyItems() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        UUID flat = w.flat("RB-3");
        Member seller = w.person("Seller", Role.OWNER);
        Member t = w.person("Tenant Buyer", Role.TENANT);
        w.owner(flat, seller);
        w.tenant(flat, t, "2026-01-01");
        send(w, NotificationTestTypes.MONEY_ITEM, "rb3:money", flat, residents(flat), "TENANT-TIME MONEY");
        nts.process(w.society);
        w.endLinks(flat, seller);
        w.endLinks(flat, t);
        w.owner(flat, t);
        assertThat(inbox(w.as(t))).doesNotContain("TENANT-TIME MONEY");
        assertThat(inbox(w.as(seller))).as("the seller has no link at all now (BR-17)").doesNotContain("TENANT-TIME MONEY");
    }

    // ---------------------------------------------------------------- UNKNOWN_TYPE (ruling 4b)

    private UUID insertUnknown(UUID society, String key, Duration age) {
        UUID id = UUID.randomUUID();
        owner.update("insert into notification_request (id, society_id, created_at, created_by, updated_at, updated_by, version, type, request_key, priority, "
                + "recipient_rule, placeholder_values, transient_values, not_before, status) values (?, ?, ?, 'test', now(), 'test', 0, 'TYPE_OF_A_NEWER_VERSION', ?, "
                + "'NORMAL', cast(? as jsonb), cast(? as jsonb), false, now() - interval '1 second', 'PENDING')", id, society,
                Timestamp.from(Instant.now().minus(age)), key, "{\"kind\":\"PERSONS\",\"memberIds\":[]}", "{\"amount\":{\"t\":\"money\",\"v\":\"777.00\"}}");
        return id;
    }

    private Instant notBefore(UUID id) {
        return owner.queryForObject("select not_before from notification_request where id = ?", Timestamp.class, id).toInstant();
    }

    private Instant createdAt(UUID id) {
        return owner.queryForObject("select created_at from notification_request where id = ?", Timestamp.class, id).toInstant();
    }

    /**
     * The wait grows with the age of the request: 5 min, 15 min, 1 h, then 4 h, never past 24 h after {@code created_at}; one WARN line per
     * round with id and type only (no Value); after 24 h FAILED {@code UNKNOWN_TYPE} with the Values kept.
     */
    @Test
    void anUnknownTypeWaitsLongerEachRoundAndFailsAfterADay(CapturedOutput output) throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Map<String, Duration> ages = Map.of("u:1m", Duration.ofMinutes(1), "u:10m", Duration.ofMinutes(10), "u:30m", Duration.ofMinutes(30), "u:3h",
                Duration.ofHours(3), "u:23h", Duration.ofHours(23).plusMinutes(30), "u:24h", Duration.ofHours(24).plusMinutes(1));
        Map<String, UUID> ids = new java.util.HashMap<>();
        ages.forEach((k, a) -> ids.put(k, insertUnknown(w.society, k, a)));
        Instant before = Instant.now();
        nts.process(w.society);
        Instant after = Instant.now();
        Map<String, Duration> step = Map.of("u:1m", Duration.ofMinutes(5), "u:10m", Duration.ofMinutes(15), "u:30m", Duration.ofHours(1), "u:3h", Duration.ofHours(4));
        step.forEach((k, d) -> assertThat(notBefore(ids.get(k))).as(k).isBetween(before.plus(d).minusSeconds(1), after.plus(d).plusSeconds(1)));
        assertThat(notBefore(ids.get("u:23h"))).as("never past 24 h after created_at").isEqualTo(createdAt(ids.get("u:23h")).plus(Duration.ofHours(24)));
        Map<String, Object> failed = owner.queryForMap("select status, failure_code, placeholder_values::text as vals from notification_request where id = ?",
                ids.get("u:24h"));
        assertThat(failed).containsEntry("status", "FAILED").containsEntry("failure_code", "UNKNOWN_TYPE");
        assertThat((String) failed.get("vals")).contains("777.00");
        assertThat(owner.queryForObject("select count(*) from notification_request where society_id = ? and status = 'PENDING'", Integer.class, w.society))
                .isEqualTo(5);
        for (UUID id : ids.values()) {
            assertThat(output.getAll()).contains(id.toString());
        }
        assertThat(output.getAll()).contains("TYPE_OF_A_NEWER_VERSION").doesNotContain("777.00");
    }

    /** No spin (ruling 4b.2): after one round the society is no longer listed as having work, and the next round claims nothing. */
    @Test
    void theWorkerDoesNotSpinOnAnUnknownType() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        insertUnknown(w.society, "spin:1", Duration.ofMinutes(2));
        insertUnknown(w.society, "spin:2", Duration.ofHours(5));
        assertThat(store.societiesWithWork()).contains(w.society);
        assertThat(nts.process(w.society)).as("two claimed once").isEqualTo(2);
        assertThat(store.societiesWithWork()).as("not listed again until its time").doesNotContain(w.society);
        assertThat(nts.process(w.society)).isZero();
        assertThat(owner.queryForObject("select count(*) from notification_request where society_id = ? and status = 'PENDING'", Integer.class, w.society))
                .isEqualTo(2);
    }

    // ---------------------------------------------------------------- OBS-2 (ruling 4e)

    /** A DONE request keeps no figure; a PENDING one has it until processed (FAILED ones keep theirs: see the UNKNOWN_TYPE test). */
    @Test
    void aDoneRequestHoldsNoFigure() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Figure Person", Role.OWNER);
        SocietyContext.runAs(w.society, () -> tx.execute(s -> notifications.request(NotificationRequest.of(NotificationTestTypes.NOTICE).key("obs2:done")
                .recipients(RecipientRule.persons(m.getId())).value("flat", Value.text("OBS-FLAT")).value("amount", Value.money(new BigDecimal("12345.67")))
                .value("when", Value.omit()).value("month", Value.omit()).value("note", Value.omit()).value("kind", Value.omit()).build())));
        SocietyContext.runAs(w.society, () -> tx.execute(s -> notifications.request(NotificationRequest.of(NotificationTestTypes.BROKEN).key("obs2:failed")
                .recipients(RecipientRule.persons(m.getId())).build())));
        assertThat(owner.queryForObject("select placeholder_values::text from notification_request where society_id = ? and request_key = 'obs2:done'",
                String.class, w.society)).contains("12345.67", "OBS-FLAT");
        nts.process(w.society);
        Map<String, Object> done = owner.queryForMap("select status, placeholder_values::text as vals from notification_request where society_id = ? "
                + "and request_key = 'obs2:done'", w.society);
        assertThat(done).containsEntry("status", "DONE").containsEntry("vals", "{}");
        assertThat(owner.queryForObject("select row_to_json(r)::text from notification_request r where society_id = ? and request_key = 'obs2:done'",
                String.class, w.society)).doesNotContain("12345.67", "12,345", "OBS-FLAT"); // "12345" alone can stand in an id, a hash or a time
        assertThat(nts.inboxOf(m.getId()).get(0).get("body").toString()).as("the text lives in the Notification").contains("12,345.67");
        assertThat(owner.queryForMap("select status from notification_request where society_id = ? and request_key = 'obs2:failed'", w.society))
                .containsEntry("status", "FAILED");
    }
}
