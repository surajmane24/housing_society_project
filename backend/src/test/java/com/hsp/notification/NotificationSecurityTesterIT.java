package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import com.hsp.people.entity.Member;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Security tester, slice A (05-security-report.md): access to the own inbox for every role, guesses and hostile parameters, what the
 * inbox JSON shows, the V18 tables and the four V18 functions as the application role (hsp_app), very long and unusual texts, a request
 * that names things of another society, a type or rule an older server does not know (UNKNOWN_TYPE), and the former owner who is now
 * a tenant of the same flat (R-6, current behaviour recorded).
 */
class NotificationSecurityTesterIT extends AbstractIntegrationTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final List<String> INBOX_PATHS = List.of("GET /api/v1/me/inbox-items", "GET /api/v1/me/inbox-items/unread-count",
            "GET /api/v1/me/inbox-items/" + UUID.randomUUID(), "POST /api/v1/me/inbox-items/" + UUID.randomUUID() + "/read",
            "POST /api/v1/me/inbox-items/read-all");

    @Autowired TestLogin login;
    @Autowired MockMvc mvc;
    @Autowired NotificationService notifications;
    @Autowired NotificationTestSupport nts;
    @Autowired TransactionTemplate tx;
    @Autowired JdbcTemplate appJdbc;
    @Autowired @Qualifier("recordingPushSender") RecordingSender push;
    @Autowired @Qualifier("recordingEmailSender") RecordingSender email;
    final JdbcTemplate owner = OwnerJdbc.template();

    @BeforeEach
    @AfterEach
    void clean() {
        push.reset();
        email.reset();
    }

    // ---------------------------------------------------------------- helpers

    private void inboxOnly(UUID society, UUID member, String key, String label, UUID flat) {
        NotificationRequest.Builder b = NotificationRequest.of(NotificationTestTypes.INBOX_ONLY).key(key).recipients(RecipientRule.persons(member))
                .value("flat", Value.text(label));
        if (flat != null) {
            b.flat(flat);
        }
        SocietyContext.runAs(society, () -> tx.execute(s -> notifications.request(b.build())));
    }

    private String itemOf(UUID member) {
        return String.valueOf(nts.inboxOf(member).get(0).get("id"));
    }

    private int count(String sql, Object... args) {
        return owner.queryForObject(sql, Integer.class, args);
    }

    private static String problemWithoutVolatileFields(MvcResult r) throws Exception {
        ObjectNode n = (ObjectNode) JSON.readTree(r.getResponse().getContentAsString());
        n.remove("instance");
        n.remove("requestId");
        return n.toString();
    }

    private void exec(UUID society, String sql) {
        asApp(society, () -> {
            appJdbc.execute(sql);
            return null;
        });
    }

    private <T> T asApp(UUID society, java.util.function.Supplier<T> action) {
        return society == null ? tx.execute(s -> action.get()) : SocietyContext.runAs(society, () -> tx.execute(s -> action.get()));
    }

    // ---------------------------------------------------------------- access to the inbox

    /** No login, a made-up token, a token of nobody: 401 on all five inbox endpoints; no data in the answer. */
    @Test
    void withoutAValidLoginEveryInboxEndpointAnswers401() throws Exception {
        for (String entry : INBOX_PATHS) {
            String[] p = entry.split(" ");
            for (String bearer : new String[] {null, "Bearer garbage", "Bearer eyJhbGciOiJub25lIn0.eyJzdWIiOiJ4In0.", "Bearer "}) {
                var req = p[0].equals("GET") ? get(p[1]) : post(p[1]);
                if (bearer != null) {
                    req = req.header("Authorization", bearer);
                }
                MvcResult r = mvc.perform(req).andExpect(status().isUnauthorized()).andReturn();
                assertThat(r.getResponse().getContentAsString()).doesNotContain("Exception", "org.springframework", "inbox_item");
            }
        }
    }

    /**
     * All six roles: each reads his own item (200) and gets the same 404 for another person's item, a made-up id and the all-zero id, also
     * to read it. A guess cannot tell "exists for somebody else" from "does not exist". The other person's item stays unread.
     */
    @Test
    void everyRoleGuessingAnotherItemGetsTheSame404AsForAMadeUpId() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        List<Member> people = new ArrayList<>();
        for (Role role : Role.values()) {
            people.add(w.person("Role " + role, role));
        }
        for (Member m : people) {
            inboxOnly(w.society, m.getId(), "sec:role:" + m.getId(), "Own of " + m.getId(), null);
        }
        nts.process(w.society);
        for (int i = 0; i < people.size(); i++) {
            LoggedIn me = w.as(people.get(i));
            String own = itemOf(people.get(i).getId());
            String others = itemOf(people.get((i + 1) % people.size()).getId());
            w.api.get(me, "/api/v1/me/inbox-items/" + own).andExpect(status().isOk());
            String reference = problemWithoutVolatileFields(w.api.get(me, "/api/v1/me/inbox-items/" + UUID.randomUUID()).andExpect(status().isNotFound()).andReturn());
            for (String id : List.of(others, "00000000-0000-0000-0000-000000000000")) {
                assertThat(problemWithoutVolatileFields(w.api.get(me, "/api/v1/me/inbox-items/" + id).andExpect(status().isNotFound()).andReturn()))
                        .as("GET of %s by %s", id, people.get(i).getId()).isEqualTo(reference);
                assertThat(problemWithoutVolatileFields(w.api.post(me, "/api/v1/me/inbox-items/" + id + "/read", "").andExpect(status().isNotFound()).andReturn()))
                        .as("read of %s", id).isEqualTo(reference);
            }
            assertThat(count("select count(*) from inbox_item where id = ?::uuid and read_at is not null", others)).as("other's item stays unread").isZero();
        }
    }

    /** Another society: an admin of society B and a resident of B get 404 for A's item id, and B's counts do not move. */
    @Test
    void anotherSocietyGetsNothingAndSameAnswer() throws Exception {
        NotificationWorld a = new NotificationWorld(login, mvc);
        NotificationWorld b = new NotificationWorld(login, mvc);
        Member ma = a.person("Society A person", Role.OWNER);
        Member mb = b.person("Society B person", Role.OWNER);
        inboxOnly(a.society, ma.getId(), "sec:soc:a", "A only", null);
        inboxOnly(b.society, mb.getId(), "sec:soc:b", "B only", null);
        nts.process(a.society);
        nts.process(b.society);
        String itemA = itemOf(ma.getId());
        for (LoggedIn who : List.of(b.admin, b.as(mb))) {
            String reference = problemWithoutVolatileFields(b.api.get(who, "/api/v1/me/inbox-items/" + UUID.randomUUID()).andExpect(status().isNotFound()).andReturn());
            assertThat(problemWithoutVolatileFields(b.api.get(who, "/api/v1/me/inbox-items/" + itemA).andExpect(status().isNotFound()).andReturn())).isEqualTo(reference);
            assertThat(problemWithoutVolatileFields(b.api.post(who, "/api/v1/me/inbox-items/" + itemA + "/read", "").andExpect(status().isNotFound()).andReturn()))
                    .isEqualTo(reference);
        }
        assertThat(count("select count(*) from inbox_item where id = ?::uuid and read_at is not null", itemA)).isZero();
        b.api.post(b.as(mb), "/api/v1/me/inbox-items/read-all", "").andExpect(status().isOk());
        assertThat(count("select count(*) from inbox_item where recipient_member_id = ? and read_at is not null", ma.getId())).isZero();
    }

    /** Hostile parameters: no 500, no stack trace, nothing of the input comes back, no way to widen the list. */
    @Test
    void hostileParametersAreRefusedWithoutLeakingAnything() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member me = w.person("Param person", Role.OWNER);
        Member other = w.person("Param other", Role.OWNER);
        inboxOnly(w.society, me.getId(), "sec:param:1", "Mine", null);
        inboxOnly(w.society, other.getId(), "sec:param:2", "Theirs", null);
        nts.process(w.society);
        LoggedIn in = w.as(me);
        record Probe(String path, boolean mustBeClientError) {}
        List<Probe> probes = List.of(
                new Probe("/api/v1/me/inbox-items?category=%27%20OR%201%3D1--", true),
                new Probe("/api/v1/me/inbox-items?category=SPAM%0D%0ASet-Cookie:%20hacked=1", true),
                new Probe("/api/v1/me/inbox-items?category=%00", true),
                new Probe("/api/v1/me/inbox-items?size=1000000", true),
                new Probe("/api/v1/me/inbox-items?page=-1", true),
                new Probe("/api/v1/me/inbox-items?page=99999999999", true),
                new Probe("/api/v1/me/inbox-items?unreadOnly=maybe", true),
                new Probe("/api/v1/me/inbox-items/not-a-uuid", true),
                new Probe("/api/v1/me/inbox-items/%27%3B%20drop%20table%20inbox_item--", true),
                new Probe("/api/v1/me/inbox-items?sort=recipientMemberId,asc", false),
                new Probe("/api/v1/me/inbox-items?sort=password;drop,desc", false),
                new Probe("/api/v1/me/inbox-items?recipientMemberId=" + other.getId() + "&societyId=" + UUID.randomUUID(), false));
        for (Probe p : probes) {
            MvcResult r = mvc.perform(get(p.path()).header("Authorization", in.bearer())).andReturn();
            int status = r.getResponse().getStatus();
            String body = r.getResponse().getContentAsString();
            assertThat(status).as(p.path()).isLessThan(500);
            if (p.mustBeClientError()) {
                assertThat(status).as(p.path()).isEqualTo(400);
            }
            assertThat(body).as(p.path()).doesNotContain("Exception", "org.springframework", "java.lang", "hibernate", "select ", "Theirs", "hacked");
            assertThat(r.getResponse().getHeader("Set-Cookie")).isNull();
            if (status == 200 && body.contains("items")) {
                assertThat(body).as(p.path()).doesNotContain("Theirs");
            }
        }
    }

    /** N1 and N3: only the fields the screens need; no member id, society id, notification id, request key, address. N1 and N3 are not cacheable. */
    @Test
    void inboxAnswersShowOnlyTheDesignedFieldsAndAreNotCacheable() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        UUID flat = w.flat("S-101");
        Member me = w.person("Fields person", Role.OWNER);
        w.owner(flat, me);
        inboxOnly(w.society, me.getId(), "sec:fields", "Fields", flat);
        nts.process(w.society);
        LoggedIn in = w.as(me);
        MvcResult list = w.api.get(in, "/api/v1/me/inbox-items").andExpect(status().isOk()).andReturn();
        JsonNode item = JSON.readTree(list.getResponse().getContentAsString()).get("items").get(0);
        assertThat(fieldNames(item)).containsExactlyInAnyOrder("id", "type", "category", "title", "bodyStart", "createdAt", "read", "flatLabel");
        MvcResult one = w.api.get(in, "/api/v1/me/inbox-items/" + item.get("id").asString()).andExpect(status().isOk()).andReturn();
        JsonNode full = JSON.readTree(one.getResponse().getContentAsString());
        assertThat(fieldNames(full)).isSubsetOf("id", "type", "category", "title", "bodyStart", "createdAt", "read", "flatLabel", "body", "readAt", "source");
        for (MvcResult r : List.of(list, one)) {
            String cache = String.valueOf(r.getResponse().getHeader("Cache-Control"));
            assertThat(cache).as("a personal answer must not be stored by a shared cache").contains("no-store");
            assertThat(r.getResponse().getContentAsString()).doesNotContain(me.getId().toString(), w.society.toString(), "sec:fields", "recipient");
        }
    }

    private static Set<String> fieldNames(JsonNode n) {
        Set<String> out = new TreeSet<>();
        n.propertyNames().forEach(out::add);
        return out;
    }

    // ---------------------------------------------------------------- R-6 / R-6a (turned round on purpose in T-E0, Manager ruling 4a.5)

    /**
     * R-6a (Manager ruling 4a; turned round on purpose by the slice E developer in T-E0, dev notes 11): a former owner who is now a tenant
     * of the same flat no longer sees, nor opens, the money items (relation-bound Category) made while he was the owner; a notice of the
     * same time (BR-17 Category) stays visible. Nothing of the new owner is shown. Was: "still sees the items of his owner time".
     */
    @Test
    void r6_formerOwnerNowTenantStillSeesTheItemsOfHisOwnerTime() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        UUID flat = w.flat("R6-1");
        Member olga = w.person("Olga former owner", Role.OWNER);
        w.owner(flat, olga);
        SocietyContext.runAs(w.society, () -> tx.execute(s -> notifications.request(NotificationRequest.of(NotificationTestTypes.MONEY_ITEM).key("sec:r6:owner")
                .recipients(RecipientRule.flatResidents(flat, LinkRelation.OWNER)).flat(flat).value("flat", Value.text("OWNER-TIME FIGURE 12,000")).build())));
        SocietyContext.runAs(w.society, () -> tx.execute(s -> notifications.request(NotificationRequest.of(NotificationTestTypes.INBOX_ONLY).key("sec:r6:notice")
                .recipients(RecipientRule.flatResidents(flat, LinkRelation.OWNER)).flat(flat).value("flat", Value.text("OWNER-TIME NOTICE")).build())));
        nts.process(w.society);
        w.endLinks(flat, olga);
        Member buyer = w.person("Bram buyer", Role.OWNER);
        w.owner(flat, buyer);
        w.tenant(flat, olga, "2026-12-01");
        SocietyContext.runAs(w.society, () -> tx.execute(s -> notifications.request(NotificationRequest.of(NotificationTestTypes.MONEY_ITEM).key("sec:r6:buyer")
                .recipients(RecipientRule.flatResidents(flat, LinkRelation.OWNER)).flat(flat).value("flat", Value.text("BUYER-TIME FIGURE 99,000")).build())));
        nts.process(w.society);
        LoggedIn olgaNow = w.as(olga);
        String body = w.api.get(olgaNow, "/api/v1/me/inbox-items").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(body).as("R-6a: the money item of his owner time is hidden now that he is a tenant").doesNotContain("OWNER-TIME FIGURE");
        assertThat(body).as("the notice of the same time stays (BR-17)").contains("OWNER-TIME NOTICE");
        assertThat(body).as("never the item made for the new owner").doesNotContain("BUYER-TIME");
        w.api.get(olgaNow, "/api/v1/me/inbox-items/unread-count").andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.count").value(1));
        String moneyOfOwnerTime = String.valueOf(owner.queryForMap("select id from inbox_item where recipient_member_id = ? and type = ?", olga.getId(),
                NotificationTestTypes.MONEY_ITEM).get("id"));
        w.api.get(olgaNow, "/api/v1/me/inbox-items/" + moneyOfOwnerTime).andExpect(status().isNotFound());
        w.api.post(olgaNow, "/api/v1/me/inbox-items/" + moneyOfOwnerTime + "/read", "").andExpect(status().isNotFound());
        String buyerItem = itemOf(buyer.getId());
        w.api.get(olgaNow, "/api/v1/me/inbox-items/" + buyerItem).andExpect(status().isNotFound());
        assertThat(count("select count(*) from inbox_item where recipient_member_id = ?", olga.getId())).as("nothing is deleted").isEqualTo(2);
    }

    // ---------------------------------------------------------------- the V18 tables as hsp_app

    private static final List<String> SLICE_A_TABLES = List.of("notification_request", "notification", "inbox_item", "delivery", "delivery_attempt",
            "notification_preference", "society_notification_settings", "email_confirmation");

    /** The application role cannot switch off or bypass row-level security, cannot remove rows (retention runs in a function), cannot truncate. */
    @Test
    void theApplicationRoleCannotWeakenOrBypassTheTables() throws Exception {
        Map<String, Object> role = appJdbc.queryForMap("select rolsuper, rolbypassrls, rolcreaterole, rolcreatedb from pg_roles where rolname = current_user");
        assertThat(role.values()).as("hsp_app is no superuser, no BYPASSRLS, no CREATEROLE, no CREATEDB").containsOnly(false);
        NotificationWorld a = new NotificationWorld(login, mvc);
        for (String table : SLICE_A_TABLES) {
            assertThatThrownBy(() -> asApp(a.society, () -> appJdbc.update("delete from " + table))).as("DELETE on " + table).rootCause().hasMessageContaining("permission denied");
            assertThatThrownBy(() -> exec(a.society, "truncate " + table)).as("TRUNCATE on " + table).rootCause().hasMessageContaining("permission denied");
            assertThatThrownBy(() -> exec(a.society, "alter table " + table + " disable row level security")).as("DISABLE RLS on " + table)
                    .rootCause().hasMessageContaining("must be owner");
            assertThatThrownBy(() -> exec(a.society, "drop policy society_isolation on " + table)).as("DROP POLICY on " + table)
                    .rootCause().hasMessageContaining("must be owner");
            assertThat(owner.queryForObject("select relrowsecurity from pg_class where oid = ?::regclass", Boolean.class, table)).as("RLS on " + table).isTrue();
        }
        assertThatThrownBy(() -> asApp(a.society, () -> appJdbc.update("delete from email_daily_count"))).rootCause().hasMessageContaining("permission denied");
        assertThatThrownBy(() -> exec(a.society, "create table public.sec_probe (x int)")).rootCause().hasMessageContaining("permission denied");
    }

    /** WITH CHECK: society A cannot write a row for society B and cannot move its own row to B. */
    @Test
    void aBoundSocietyCannotWriteOrMoveRowsIntoAnotherSociety() throws Exception {
        NotificationWorld a = new NotificationWorld(login, mvc);
        NotificationWorld b = new NotificationWorld(login, mvc);
        a.settings(true, true);
        assertThatThrownBy(() -> asApp(a.society, () -> appJdbc.update("insert into society_notification_settings (id, society_id, created_at, created_by, "
                + "updated_at, updated_by) values (?, ?, now(), 'x', now(), 'x')", UUID.randomUUID(), b.society))).rootCause().hasMessageContaining("row-level security");
        assertThatThrownBy(() -> asApp(a.society, () -> appJdbc.update("update society_notification_settings set society_id = ? where society_id = ?",
                b.society, a.society))).rootCause().hasMessageContaining("row-level security");
        assertThat(count("select count(*) from society_notification_settings where society_id = ?", a.society)).isEqualTo(1);
        assertThat(count("select count(*) from society_notification_settings where society_id = ?", b.society)).isZero();
        // an update of B's rows from A touches nothing
        b.settings(true, true);
        int touched = asApp(a.society, () -> appJdbc.update("update society_notification_settings set due_soon_days = 9 where society_id = ?", b.society));
        assertThat(touched).isZero();
    }

    // ---------------------------------------------------------------- the four V18 functions

    /** Owner, SECURITY DEFINER, a fixed search path, no EXECUTE for PUBLIC, EXECUTE for the application role, what each one returns. */
    @Test
    void theFourFunctionsAreNarrowAndLockedDown() {
        String app = appJdbc.queryForObject("select current_user", String.class);
        Map<String, List<String>> expected = Map.of(
                "societies_with_notification_work", List.of("SETOF uuid", ""),
                "societies_with_auto_dues_reminders", List.of("SETOF uuid", ""),
                "purge_old_notifications", List.of("integer", ""),
                "release_push_token", List.of("integer", "p_token_hash text"));
        for (var e : expected.entrySet()) {
            Map<String, Object> f = owner.queryForMap("select p.prosecdef, pg_get_userbyid(p.proowner) as owner, coalesce(array_to_string(p.proconfig, ','), '') as config, "
                    + "coalesce(array_to_string(p.proacl, ','), '') as acl, pg_get_function_result(p.oid) as result, pg_get_function_arguments(p.oid) as args "
                    + "from pg_proc p join pg_namespace n on n.oid = p.pronamespace where n.nspname = 'hsp_rls' and p.proname = ?", e.getKey());
            assertThat(f.get("prosecdef")).as(e.getKey()).isEqualTo(true);
            assertThat(f.get("owner")).as(e.getKey() + " owner").isNotEqualTo(app);
            assertThat((String) f.get("config")).as(e.getKey()).contains("search_path=pg_catalog, pg_temp");
            assertThat(f.get("result")).as(e.getKey() + " returns").isEqualTo(e.getValue().get(0));
            assertThat(f.get("args")).as(e.getKey() + " arguments").isEqualTo(e.getValue().get(1));
            List<String> acl = List.of(((String) f.get("acl")).split(","));
            assertThat(acl).as(e.getKey() + " ACL has no PUBLIC entry").noneMatch(x -> x.startsWith("="));
            assertThat(acl).as(e.getKey() + " ACL gives the application role EXECUTE").anyMatch(x -> x.startsWith(app + "=X"));
        }
    }

    /** societies_with_notification_work: ids of societies with a due PENDING request only; nothing for a FAILED, DONE or not-yet-due request. */
    @Test
    void theWorkFunctionGivesIdsOfSocietiesWithDueWorkOnly() throws Exception {
        NotificationWorld due = new NotificationWorld(login, mvc);
        NotificationWorld later = new NotificationWorld(login, mvc);
        NotificationWorld done = new NotificationWorld(login, mvc);
        Member md = due.person("W due", Role.OWNER);
        Member ml = later.person("W later", Role.OWNER);
        Member mn = done.person("W done", Role.OWNER);
        inboxOnly(due.society, md.getId(), "sec:work:due", "x", null);
        SocietyContext.runAs(later.society, () -> tx.execute(s -> notifications.request(NotificationRequest.of(NotificationTestTypes.INBOX_ONLY).key("sec:work:later")
                .recipients(RecipientRule.persons(ml.getId())).value("flat", Value.text("x")).notBefore(Instant.now().plus(1, ChronoUnit.DAYS)).build())));
        inboxOnly(done.society, mn.getId(), "sec:work:done", "x", null);
        nts.process(done.society);
        List<UUID> unbound = asApp(null, () -> appJdbc.queryForList("select s from hsp_rls.societies_with_notification_work() s", UUID.class));
        assertThat(unbound).contains(due.society).doesNotContain(later.society, done.society);
        // bound to another society the function still answers ids only, the same for everybody (a worker lists, then binds one society)
        List<UUID> bound = asApp(done.society, () -> appJdbc.queryForList("select s from hsp_rls.societies_with_notification_work() s", UUID.class));
        assertThat(bound).contains(due.society);
        // the app role cannot read the request the id came from while bound elsewhere or unbound
        assertThat(asApp(done.society, () -> appJdbc.queryForObject("select count(*) from notification_request where society_id = ?", Long.class, due.society))).isZero();
    }

    /** societies_with_auto_dues_reminders: only societies with the switch On, a live setting and a live society. */
    @Test
    void theAutoRemindersFunctionGivesOnlySocietiesWithTheSwitchOn() throws Exception {
        NotificationWorld on = new NotificationWorld(login, mvc);
        NotificationWorld off = new NotificationWorld(login, mvc);
        NotificationWorld removed = new NotificationWorld(login, mvc);
        for (var e : List.of(Map.entry(on.society, "false"), Map.entry(off.society, "false"), Map.entry(removed.society, "true"))) {
            owner.update("delete from society_notification_settings where society_id = ?", e.getKey());
        }
        String insert = "insert into society_notification_settings (id, society_id, created_at, created_by, updated_at, updated_by, auto_dues_reminders, deleted_at, "
                + "deleted_by) values (?, ?, now(), 'test', now(), 'test', ?, %s)";
        owner.update(String.format(insert, "null, null"), UUID.randomUUID(), on.society, true);
        owner.update(String.format(insert, "null, null"), UUID.randomUUID(), off.society, false);
        owner.update(String.format(insert, "now(), 'test'"), UUID.randomUUID(), removed.society, true);
        List<UUID> ids = asApp(null, () -> appJdbc.queryForList("select s from hsp_rls.societies_with_auto_dues_reminders() s", UUID.class));
        assertThat(ids).contains(on.society).doesNotContain(off.society, removed.society);
    }

    /**
     * purge_old_notifications: no parameters (a caller cannot choose an age), works on the public tables even when the caller search
     * path and a temporary table of the same name try to hide them, keeps a PENDING request of any age and a 89-day-old finished one.
     */
    @Test
    void thePurgeFunctionCannotBeSteeredByTheCaller() throws Exception {
        owner.update("insert into email_daily_count (day, sent) values (current_date - 30, 1) on conflict (day) do nothing");
        assertThatThrownBy(() -> asApp(null, () -> appJdbc.queryForObject("select hsp_rls.purge_old_notifications(0)", Integer.class)))
                .rootCause().hasMessageContaining("does not exist");
        assertThatThrownBy(() -> exec(null, "create temp table email_daily_count (day date, sent int)")).as("no TEMP privilege: nothing can hide in pg_temp")
                .rootCause().hasMessageContaining("permission denied to create temporary tables");
        asApp(null, () -> {
            appJdbc.execute("set local search_path = pg_temp, public"); // the function sets its own path
            appJdbc.queryForObject("select hsp_rls.purge_old_notifications()", Integer.class);
            return null;
        });
        assertThat(count("select count(*) from email_daily_count where day = current_date - 30")).as("the real old row went").isZero();

        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Purge person", Role.OWNER);
        for (String key : List.of("sec:purge:pending", "sec:purge:89")) {
            inboxOnly(w.society, m.getId(), key, "x", null);
        }
        nts.process(w.society);
        SocietyContext.runAs(w.society, () -> tx.execute(s -> notifications.request(NotificationRequest.of(NotificationTestTypes.INBOX_ONLY).key("sec:purge:pending2")
                .recipients(RecipientRule.persons(m.getId())).value("flat", Value.text("x")).notBefore(Instant.now().plus(400, ChronoUnit.DAYS)).build())));
        owner.update("update notification_request set created_at = now() - interval '400 days' where society_id = ? and request_key = 'sec:purge:pending2'", w.society);
        owner.update("update notification_request set created_at = now() - interval '89 days' where society_id = ? and request_key = 'sec:purge:89'", w.society);
        owner.update("update notification_request set created_at = now() - interval '91 days' where society_id = ? and request_key = 'sec:purge:pending'", w.society);
        asApp(null, () -> appJdbc.queryForObject("select hsp_rls.purge_old_notifications()", Integer.class));
        assertThat(count("select count(*) from notification_request where society_id = ? and request_key = 'sec:purge:pending2'", w.society))
                .as("a waiting request is never removed").isEqualTo(1);
        assertThat(count("select count(*) from notification_request where society_id = ? and request_key = 'sec:purge:89'", w.society)).isEqualTo(1);
        assertThat(count("select count(*) from notification_request where society_id = ? and request_key = 'sec:purge:pending'", w.society))
                .as("a finished request of 91 days is removed with its notification").isZero();
    }

    /** release_push_token: needs a bound society, accepts only a 64-character lower-case hex hash, removes only rows of OTHER societies. */
    @Test
    void releasePushTokenNeedsASocietyAGoodHashAndTouchesOnlyOtherSocieties() throws Exception {
        NotificationWorld a = new NotificationWorld(login, mvc);
        NotificationWorld b = new NotificationWorld(login, mvc);
        Member ma = a.person("Device A", Role.OWNER);
        Member mb = b.person("Device B", Role.OWNER);
        String hash = "ab".repeat(32);
        String other = "cd".repeat(32);
        insertDevice(a, ma, hash);
        insertDevice(b, mb, hash);
        insertDevice(b, mb, other);
        for (String bad : new String[] {null, "", "x", hash.toUpperCase(), hash + "0", hash.substring(1), "'; drop table device_registration; --" + "0".repeat(30), "ab".repeat(31) + "g1"}) {
            assertThatThrownBy(() -> asApp(a.society, () -> appJdbc.queryForObject("select hsp_rls.release_push_token(?)", Integer.class, bad)))
                    .as("hash: " + bad).rootCause().hasMessageContaining("not a token hash");
        }
        assertThatThrownBy(() -> asApp(null, () -> appJdbc.queryForObject("select hsp_rls.release_push_token(?)", Integer.class, hash)))
                .rootCause().hasMessageContaining("no society is bound");
        assertThat(count("select count(*) from device_registration where push_token_hash in (?, ?)", hash, other)).isEqualTo(3);
        Integer removed = asApp(a.society, () -> appJdbc.queryForObject("select hsp_rls.release_push_token(?)", Integer.class, hash));
        assertThat(removed).isEqualTo(1);
        assertThat(count("select count(*) from device_registration where society_id = ? and push_token_hash = ?", a.society, hash)).as("own row stays").isEqualTo(1);
        assertThat(count("select count(*) from device_registration where society_id = ? and push_token_hash = ?", b.society, hash)).isZero();
        assertThat(count("select count(*) from device_registration where society_id = ? and push_token_hash = ?", b.society, other)).as("another hash stays").isEqualTo(1);
    }

    private void insertDevice(NotificationWorld w, Member m, String hash) {
        LoggedIn session = w.as(m);
        owner.update("insert into device_registration (id, society_id, member_id, session_id, installation_id, platform, provider, push_token, push_token_hash, "
                + "app_language, created_at, last_seen_at) values (?, ?, ?, ?, ?, 'ANDROID', 'FCM', ?, ?, 'en', now(), now())", UUID.randomUUID(), w.society,
                m.getId(), session.sessionId(), UUID.randomUUID(), "token-" + UUID.randomUUID(), hash);
    }

    // ---------------------------------------------------------------- requests that name things of another society

    /**
     * A request of society A that names a member or a flat of society B reaches nobody in B, writes nothing for B, and a flat id of B on the
     * request fails only that request (FAILED, nothing created) while a good request of the same round goes through.
     */
    @Test
    void aRequestOfOneSocietyNeverReachesPeopleOrFlatsOfAnother() throws Exception {
        NotificationWorld a = new NotificationWorld(login, mvc);
        NotificationWorld b = new NotificationWorld(login, mvc);
        Member ma = a.person("Cross A", Role.OWNER);
        Member mb = b.person("Cross B", Role.OWNER);
        UUID flatB = b.flat("X-1");
        b.owner(flatB, mb);
        assertThatThrownBy(() -> SocietyContext.runAs(a.society, () -> tx.execute(s -> notifications.request(NotificationRequest.of(NotificationTestTypes.INBOX_ONLY)
                .key("sec:cross:flatid").recipients(RecipientRule.persons(ma.getId())).flat(flatB).value("flat", Value.text("flat of B on the request")).build()))))
                .rootCause().hasMessageContaining("fk_notification_request_flat");
        SocietyContext.runAs(a.society, () -> tx.execute(s -> {
            notifications.request(NotificationRequest.of(NotificationTestTypes.INBOX_ONLY).key("sec:cross:member").recipients(RecipientRule.persons(mb.getId(), ma.getId()))
                    .value("flat", Value.text("to B member")).build());
            notifications.request(NotificationRequest.of(NotificationTestTypes.INBOX_ONLY).key("sec:cross:flat").recipients(RecipientRule.flatResidents(flatB, LinkRelation.OWNER))
                    .value("flat", Value.text("to B flat")).build());
            notifications.request(NotificationRequest.of(NotificationTestTypes.INBOX_ONLY).key("sec:cross:good").recipients(RecipientRule.persons(ma.getId()))
                    .value("flat", Value.text("good")).build());
            return null;
        }));
        nts.process(a.society);
        assertThat(nts.inboxOf(mb.getId())).as("nothing for the person of B").isEmpty();
        assertThat(count("select count(*) from notification where recipient_member_id = ?", mb.getId())).isZero();
        assertThat(count("select count(*) from notification where society_id = ?", b.society)).isZero();
        assertThat(count("select count(*) from inbox_item where society_id = ? and flat_id = ?", a.society, flatB)).isZero();
        assertThat(nts.request(a.society, NotificationTestTypes.INBOX_ONLY, "sec:cross:member").get("status")).isEqualTo("DONE");
        assertThat(nts.request(a.society, NotificationTestTypes.INBOX_ONLY, "sec:cross:member").get("recipient_count")).isEqualTo(1);
        assertThat(nts.request(a.society, NotificationTestTypes.INBOX_ONLY, "sec:cross:flat").get("recipient_count")).isEqualTo(0);
        assertThat(count("select count(*) from notification_request where society_id = ? and request_key = 'sec:cross:flatid'", a.society)).as("a flat of B on the request is refused at once, in the caller's transaction").isZero();
        assertThat(nts.request(a.society, NotificationTestTypes.INBOX_ONLY, "sec:cross:good").get("status")).isEqualTo("DONE");
    }

    // ---------------------------------------------------------------- UNKNOWN_TYPE and rolling deployment

    /**
     * What a server does with a request it cannot understand (a type, a Recipient rule kind or a Value kind of a newer version). Turned round
     * on purpose in T-E0 (Manager ruling 4b.3, dev notes 11); was "FAILED for good at once". Now: 1 hour old → stays PENDING with a later
     * {@code not_before} (a newer server may take it), nothing is created; 25 hours old → FAILED {@code UNKNOWN_TYPE} and keeps its Values.
     * The others of the round are processed, and a later round in the same minute does not look at the PENDING ones again.
     */
    @Test
    void aRequestOfANewerVersionFailsForGoodAndDoesNotPoisonTheRound() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Newer person", Role.OWNER);
        String rule = "{\"kind\":\"PERSONS\",\"memberIds\":[\"" + m.getId() + "\"]}";
        String values = "{\"flat\":{\"t\":\"text\",\"v\":\"x\"}}";
        for (String age : new String[] {"1 hour", "25 hours"}) {
            String k = age.replace(" ", "");
            insertRaw(w.society, "FUTURE_TYPE_FROM_NEXT_RELEASE", "sec:new:type:" + k, rule, values, age);
            insertRaw(w.society, NotificationTestTypes.INBOX_ONLY, "sec:new:rule:" + k, "{\"kind\":\"FUTURE_RULE\",\"memberIds\":[]}", values, age);
            insertRaw(w.society, NotificationTestTypes.INBOX_ONLY, "sec:new:value:" + k, rule, "{\"flat\":{\"t\":\"hologram\",\"v\":\"x\"}}", age);
        }
        inboxOnly(w.society, m.getId(), "sec:new:good", "good", null);
        Instant before = Instant.now();
        nts.process(w.society);
        for (String[] r : new String[][] {{"FUTURE_TYPE_FROM_NEXT_RELEASE", "sec:new:type:"}, {NotificationTestTypes.INBOX_ONLY, "sec:new:rule:"},
                {NotificationTestTypes.INBOX_ONLY, "sec:new:value:"}}) {
            Map<String, Object> young = owner.queryForMap("select status, failure_code, not_before, placeholder_values::text as vals from notification_request "
                    + "where society_id = ? and type = ? and request_key = ?", w.society, r[0], r[1] + "1hour");
            assertThat(young.get("status")).as(r[1] + " 1 h old stays PENDING").isEqualTo("PENDING");
            assertThat(((java.sql.Timestamp) young.get("not_before")).toInstant()).as(r[1] + " is looked at again in 1 hour (step for an age under 80 min)")
                    .isAfter(before.plus(59, ChronoUnit.MINUTES));
            Map<String, Object> old = owner.queryForMap("select status, failure_code, placeholder_values::text as vals from notification_request "
                    + "where society_id = ? and type = ? and request_key = ?", w.society, r[0], r[1] + "25hours");
            assertThat(old).as(r[1] + " 25 h old").containsEntry("status", "FAILED").containsEntry("failure_code", "UNKNOWN_TYPE");
            assertThat((String) old.get("vals")).as("FAILED keeps its Values (runbook)").isNotEqualTo("{}");
        }
        assertThat(nts.request(w.society, NotificationTestTypes.INBOX_ONLY, "sec:new:good")).containsEntry("status", "DONE");
        assertThat(nts.inboxOf(m.getId())).hasSize(1);
        assertThat(nts.process(w.society)).as("a later round does not look at them again before their time").isZero();
        assertThat(count("select count(*) from notification_request where society_id = ? and status = 'PENDING'", w.society)).isEqualTo(3);
    }

    private void insertRaw(UUID society, String type, String key, String rule, String values, String age) {
        owner.update("insert into notification_request (id, society_id, created_at, created_by, updated_at, updated_by, version, type, request_key, priority, "
                + "recipient_rule, placeholder_values, transient_values, not_before, status) values (?, ?, now() - cast(? as interval), 'test', now(), 'test', 0, ?, ?, "
                + "'NORMAL', cast(? as jsonb), cast(? as jsonb), false, now() - interval '1 minute', 'PENDING')", UUID.randomUUID(), society, age, type, key, rule,
                values);
    }

    // ---------------------------------------------------------------- very long and unusual texts

    /**
     * Very long Values (100,000 characters, thousands of emoji, thousands of combining marks, 20,000 lines): the request is DONE, every
     * stored text fits its column, a cut never splits an emoji, and the push texts keep their limits.
     */
    @Test
    void veryLongAndUnusualValuesAreCutSafelyInEveryChannelText() throws Exception {
        var admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        UUID me = admin.member().getId();
        owner.update("update person set email = 'long@example.com', email_confirmed_at = now() where id = ?", admin.person().getId());
        List<String> inputs = List.of("A".repeat(100_000), "\uD83D\uDE00".repeat(5_000), "e" + "\u0301".repeat(5_000), ("line\n").repeat(20_000),
                "x ".repeat(60) + "\uD83D\uDE00".repeat(200), "क्ष".repeat(3_000));
        int i = 0;
        for (String input : inputs) {
            String key = "sec:long:" + i++;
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
            assertThat(title.codePointCount(0, title.length())).isLessThanOrEqualTo(300);
            assertThat(body.codePointCount(0, body.length())).isLessThanOrEqualTo(4000);
            for (String text : List.of(title, body)) {
                for (int k = 0; k < text.length(); k++) {
                    char ch = text.charAt(k);
                    if (Character.isHighSurrogate(ch)) {
                        assertThat(k + 1 < text.length() && Character.isLowSurrogate(text.charAt(k + 1))).as("no split emoji in %s", t.get("c")).isTrue();
                        k++;
                    } else {
                        assertThat(Character.isLowSurrogate(ch)).as("no lone surrogate in %s", t.get("c")).isFalse();
                    }
                }
            }
            if (t.get("c").equals("PUSH")) {
                assertThat(title.codePointCount(0, title.length())).isLessThanOrEqualTo(65);
                assertThat(body.codePointCount(0, body.length())).isLessThanOrEqualTo(240);
                assertThat(body).doesNotContain("\n");
            }
        }
    }
}
