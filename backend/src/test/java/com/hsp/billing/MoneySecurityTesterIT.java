package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.money.InrFormat;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.notification.NotificationTestSupport;
import com.hsp.notification.RecordingSender;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.NotificationService.PreviewRecipient;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Source;
import com.hsp.notification.api.SourceKinds;
import com.hsp.notification.api.Value;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * SECURITY TESTER (F-010 slice E, money types): who may send dues reminders (E1 to E4), what a request body or a filter can steer, what
 * the previews show, whether one worker batch (BUG-6: {@code RecipientFinder.findAll}, {@code FlatResidentsResolver.candidatesOfAll},
 * Preferences once per Category, {@code NotificationStore.insertExpansion}) gives every request exactly the Recipients, relations,
 * figures, contact facts and Channel plans it gets alone, and (SEC-7, turned round on purpose by the developer at T-END after the
 * Manager's ruling E4 a) a money Delivery queued before an owner link ended.
 */
@ExtendWith(OutputCaptureExtension.class)
class MoneySecurityTesterIT extends ResidentWorldSupport {

    private static final Set<String> DUES = Set.of("DUES_REMINDER", "DUES_OVERDUE", "DUES_DUE_SOON");

    @Autowired NotificationTestSupport nts;
    @Autowired NotificationService notifications;
    @Autowired TransactionTemplate tx;
    @Autowired @Qualifier("recordingEmailSender") RecordingSender email;

    private UUID society() {
        return admin.society().getId();
    }

    private int duesRequests(UUID society) {
        return owner.queryForObject("select count(*) from notification_request where society_id = ? and type in ('DUES_REMINDER','DUES_OVERDUE','DUES_DUE_SOON')",
                Integer.class, society);
    }

    private static String key() {
        return "{\"requestKey\":\"" + UUID.randomUUID() + "\"}";
    }

    private String body(org.springframework.test.web.servlet.ResultActions r) throws Exception {
        return r.andReturn().getResponse().getContentAsString();
    }

    private Member family(String flatId) throws Exception {
        Member fam = BillsApiSupport.person(login, admin, "Fay Family", Role.FAMILY_MEMBER);
        api.post(admin, "/api/v1/flats/" + flatId + "/family", "{\"household\":\"OWNER\",\"person\":" + BillingApi.existing(fam.getId())
                + ",\"familyRelation\":\"SPOUSE\"}").andExpect(status().isCreated());
        return fam;
    }

    private void contactable(Member m, String address, boolean confirmed) {
        owner.update("update person set email = ?, email_confirmed_at = " + (confirmed ? "now()" : "null") + " where id = (select person_id from society_member where id = ?)",
                address, m.getId());
    }

    private static String money(Object o) {
        return InrFormat.format(new BigDecimal(o.toString()));
    }

    /** The "My dues" total of this member for one flat, as his own screen shows it. */
    private String myTotal(Member m, String flatId) throws Exception {
        String json = api.get(as(m), "/api/v1/my-dues").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Object> t = JsonPath.read(json, "$.flats[?(@.flatId == '" + flatId + "')].totalDues");
        assertThat(t).as("my-dues of " + m.getId() + " for " + flatId).hasSize(1);
        return money(t.get(0));
    }

    // ------------------------------------------------------------------------------------------------ E1 to E4: who may

    /**
     * E1 to E4 need DUES_REMIND (Society Admin, Treasurer) of the flat's own society: no login 401; Committee member, an unlinked Owner,
     * the flat's own Owner, Tenant and Family member 403 on all four; a Treasurer of another society gets the same 404 as for a made-up
     * id and his bulk list never contains the flat; the admin of the first society cannot remind a flat of the second either. Nothing is
     * requested in either society by any refused call; the admin's own call works (control).
     */
    @Test
    void remindersAreForAdminAndTreasurerOfTheFlatsOwnSocietyOnly() throws Exception {
        residentWorld("SA");
        Member fam = family(flat);
        LoggedIn adminA = admin;
        String flatA = flat;
        UUID societyA = society();
        // the second society, with a flat that has dues and an owner
        society("SZ", 1, "500.00", LocalDate.of(2027, 1, 31), YearMonth.of(2027, 2), OFF);
        String flatB = flats.get(0);
        BillsApiSupport.addOwner(api, admin, flatB, BillsApiSupport.person(login, admin, "Bob Owner", Role.OWNER));
        day(LocalDate.of(2027, 2, 1));
        run(YearMonth.of(2027, 2));
        day(LocalDate.of(2027, 2, 2));
        LoggedIn adminB = admin;
        UUID societyB = society();
        LoggedIn treasurerB = as(BillsApiSupport.person(login, adminB, "Tom Treasurer B", Role.TREASURER));
        LoggedIn a = login.login(adminA.member(), "WEB");
        adminA = new LoggedIn(adminA.society(), a.person(), a.member(), a.sessionId(), a.bearer());
        admin = adminA;
        nts.process(societyA);
        nts.process(societyB);

        String e1 = "/api/v1/flat-accounts/" + flatA + "/reminder";
        // no login: 401 on all four, nothing leaks
        for (var call : List.of(get(e1), post(e1).contentType(MediaType.APPLICATION_JSON).content(key()),
                post("/api/v1/dues/reminders/preview").contentType(MediaType.APPLICATION_JSON).content("{}"),
                post("/api/v1/dues/reminders").contentType(MediaType.APPLICATION_JSON).content(key()))) {
            assertThat(mvc.perform(call).andReturn().getResponse().getStatus()).isEqualTo(401);
        }
        // residents and the committee member: 403 on all four
        List<LoggedIn> refused = new ArrayList<>(List.of(as(BillsApiSupport.person(login, adminA, "Carl Committee", Role.COMMITTEE_MEMBER)),
                as(BillsApiSupport.person(login, adminA, "Olaf Unlinked Owner", Role.OWNER)), as(newOwner), as(tenant), as(fam)));
        for (LoggedIn who : refused) {
            api.get(who, e1).andExpect(status().isForbidden());
            api.post(who, e1, key()).andExpect(status().isForbidden());
            api.post(who, "/api/v1/dues/reminders/preview", "{}").andExpect(status().isForbidden());
            api.post(who, "/api/v1/dues/reminders", key()).andExpect(status().isForbidden());
        }
        // another society: the same 404 as a made-up flat, both ways; its bulk list never holds the other society's flat
        String madeUp = body(api.get(adminA, "/api/v1/flat-accounts/" + UUID.randomUUID() + "/reminder").andExpect(status().isNotFound()));
        for (var pair : List.of(Map.entry(treasurerB, flatA), Map.entry(adminB, flatA), Map.entry(adminA, flatB))) {
            String p = "/api/v1/flat-accounts/" + pair.getValue() + "/reminder";
            String got = body(api.get(pair.getKey(), p).andExpect(status().isNotFound()));
            assertThat((Object) JsonPath.read(got, "$.code")).isEqualTo(JsonPath.read(madeUp, "$.code"));
            assertThat((Object) JsonPath.read(got, "$.title")).isEqualTo(JsonPath.read(madeUp, "$.title"));
            // the flat id appears only as the caller's own path in "instance"; no label, no figure of the other society
            assertThat(got).doesNotContain("SA-1").doesNotContain("SZ-1").doesNotContain("totalDues");
            api.post(pair.getKey(), p, key()).andExpect(status().isNotFound());
        }
        String bulkB = body(api.post(treasurerB, "/api/v1/dues/reminders/preview", "{}").andExpect(status().isOk()));
        assertThat(JsonPath.<Integer>read(bulkB, "$.flatsInList")).isEqualTo(1);
        String sentB = body(api.post(treasurerB, "/api/v1/dues/reminders", key()).andExpect(status().isOk()));
        assertThat(sentB).doesNotContain(flatA);
        assertThat(duesRequests(societyA)).as("nothing requested in A by any refused or foreign call").isZero();
        assertThat(owner.queryForObject("select count(*) from notification_request where society_id = ? and type = 'DUES_REMINDER' and flat_id = ?::uuid", Integer.class,
                societyB, flatA)).isZero();

        // control: the admin of A may, and the Treasurer of A may preview
        api.get(as(BillsApiSupport.person(login, adminA, "Tia Treasurer", Role.TREASURER)), e1).andExpect(status().isOk());
        api.post(adminA, e1, key()).andExpect(status().isOk());
        assertThat(duesRequests(societyA)).isEqualTo(1);
    }

    // ------------------------------------------------------------------------------------------------ bodies and filters

    /**
     * Mass assignment and filters: a send body that names another flat, society, member, type, text or figures changes nothing (only the
     * form key counts, the flat is the path's, the figures are each person's own); bulk filters that name flats or a society are ignored,
     * SQL and wildcard text in {@code search} find nothing, a 31-character search and an unknown band are 400.
     */
    @Test
    void bodiesAndFiltersCannotSteerFlatsRecipientsTextOrSociety() throws Exception {
        residentWorld("SB");
        UUID societyA = society();
        Member stranger = BillsApiSupport.person(login, admin, "Stan Stranger", Role.OWNER);
        String hostile = "{\"requestKey\":\"" + UUID.randomUUID() + "\",\"flatId\":\"" + UUID.randomUUID() + "\",\"societyId\":\"" + UUID.randomUUID()
                + "\",\"type\":\"BILL_ISSUED\",\"recipients\":[{\"memberId\":\"" + stranger.getId() + "\"}],\"memberIds\":[\"" + stranger.getId()
                + "\"],\"requestedBy\":\"" + stranger.getId() + "\",\"text\":\"PAY TO 9999 HACKED\",\"values\":{\"total\":\"1.00\",\"society\":\"HACKED\"}}";
        String sent = body(api.post(admin, "/api/v1/flat-accounts/" + flat + "/reminder", hostile).andExpect(status().isOk()));
        assertThat(JsonPath.<Integer>read(sent, "$.recipients")).isEqualTo(2);
        nts.process(societyA);
        Map<String, Object> req = owner.queryForMap("select type, flat_id::text as flat, requested_by_member_id as requested_by from notification_request where society_id = ? and type in "
                + "('DUES_REMINDER','DUES_OVERDUE','DUES_DUE_SOON','BILL_ISSUED') and request_key like 'flat:%'", societyA);
        assertThat(req.get("type")).isEqualTo("DUES_REMINDER");
        assertThat(req.get("flat")).isEqualTo(flat);
        assertThat(req.get("requested_by")).isEqualTo(admin.member().getId());
        assertThat(nts.inboxOf(stranger.getId())).isEmpty();
        assertThat(nts.deliveriesOf(stranger.getId())).isEmpty();
        String ownerTotal = myTotal(newOwner, flat);
        String tenantTotal = myTotal(tenant, flat);
        for (Member m : List.of(newOwner, tenant)) {
            String all = nts.inboxOf(m.getId()).stream().filter(i -> "DUES_REMINDER".equals(i.get("type"))).map(i -> i.get("title") + "\n" + i.get("body"))
                    .collect(Collectors.joining("\n"));
            assertThat(all).contains(m == newOwner ? ownerTotal : tenantTotal).doesNotContain("HACKED").doesNotContain("9999").doesNotContain("₹1.00");
        }

        // bulk: flat ids and a society in the body are ignored; the list is the society's own dues list (already reminded: skipped)
        String foreign = "{\"flatIds\":[\"" + UUID.randomUUID() + "\"],\"societyId\":\"" + UUID.randomUUID() + "\",\"requestKey\":\"" + UUID.randomUUID() + "\"}";
        String preview = body(api.post(admin, "/api/v1/dues/reminders/preview", foreign).andExpect(status().isOk()));
        assertThat(JsonPath.<Integer>read(preview, "$.flatsInList")).isEqualTo(1);
        assertThat(JsonPath.<Integer>read(preview, "$.flatsToRemind")).isZero();
        LoggedIn colleague = login.active(admin.society(), Set.of(Role.SOCIETY_ADMIN)); // B-004: 6 previews in a minute for one person
        for (String search : List.of("' or 1=1 --", "%", "_", "\\\\", "SB-1' union select", "*")) {
            String s = body(api.post(colleague, "/api/v1/dues/reminders/preview", "{\"search\":\"" + search + "\"}").andExpect(status().isOk()));
            assertThat(JsonPath.<Integer>read(s, "$.flatsInList")).as(search).isZero();
        }
        api.post(admin, "/api/v1/dues/reminders/preview", "{\"search\":\"" + "x".repeat(31) + "\"}").andExpect(status().isBadRequest());
        api.post(admin, "/api/v1/dues/reminders/preview", "{\"band\":\"ALL_FLATS_EVERYWHERE\"}").andExpect(status().isBadRequest());
        api.post(admin, "/api/v1/dues/reminders/preview", "{\"wingId\":\"" + UUID.randomUUID() + "\"}").andExpect(status().isOk());
        assertThat(body(api.post(admin, "/api/v1/dues/reminders/preview", "{\"wingId\":\"" + UUID.randomUUID() + "\"}"))).contains("\"flatsInList\":0");
        assertThat(duesRequests(societyA)).as("only the one reminder").isEqualTo(1);
    }

    /** E1 and E3 show the committee names, relation and Channel plans only: no address, mobile number, member or person id. */
    @Test
    void previewsShowNoContactDataOrIds() throws Exception {
        residentWorld("SC");
        contactable(newOwner, "nina.sec@example.com", true);
        contactable(tenant, "tara.sec@example.com", false);
        String one = body(api.get(admin, "/api/v1/flat-accounts/" + flat + "/reminder").andExpect(status().isOk()));
        String many = body(api.post(admin, "/api/v1/dues/reminders/preview", "{}").andExpect(status().isOk()));
        for (Member m : List.of(newOwner, tenant)) {
            Map<String, Object> p = owner.queryForMap("select p.id, p.mobile from person p join society_member s on s.person_id = p.id where s.id = ?", m.getId());
            for (String answer : List.of(one, many)) {
                assertThat(answer).doesNotContain(m.getId().toString()).doesNotContain(p.get("id").toString()).doesNotContain(p.get("mobile").toString())
                        .doesNotContain(p.get("mobile").toString().substring(3)).doesNotContain("@");
            }
        }
        assertThat(JsonPath.<List<String>>read(one, "$.recipients[*].email.reason")).containsExactlyInAnyOrder("NO_CONFIRMED_EMAIL", null);
    }

    // ------------------------------------------------------------------------------------------------ BUG-6 batching

    /**
     * One worker batch with seven money requests of three flats (two BILL_ISSUED, DUES_REMINDER for three flats, DUES_OVERDUE with an
     * Owner-only rule for a flat whose tenant is another flat's owner, a rule naming FAMILY): every request gets exactly the Recipients
     * and relations the single-request preview gives it; every Recipient gets his own figures for that flat; contact facts (a confirmed
     * and an unconfirmed address) and Preferences (e-mail Off for one person) never pass to another request or person; the family member
     * gets nothing; every row carries its own request's flat. The batch is not split (no one-by-one fallback in the log).
     */
    @Test
    void oneBatchNeverMixesRecipientsRelationsFiguresContactsOrPreferences(CapturedOutput output) throws Exception {
        society("SX", 3, "1000.00", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), OFF);
        String f0 = flats.get(0);
        String f1 = flats.get(1);
        String f2 = flats.get(2);
        Member p = login.member(admin.society(), com.hsp.common.testsupport.TestLogin.randomMobile(), "Pia OwnerTenant", Set.of(Role.OWNER, Role.TENANT),
                MemberStatus.ACTIVE);
        Member q = BillsApiSupport.person(login, admin, "Quin Tenant", Role.TENANT);
        Member r = BillsApiSupport.person(login, admin, "Raj Owner", Role.OWNER);
        Member s = BillsApiSupport.person(login, admin, "Sia Owner", Role.OWNER);
        flat = f0;
        addOwnerSince(p, "2026-11-30");
        flat = f1;
        addOwnerSince(r, "2026-11-30");
        flat = f2;
        addOwnerSince(s, "2026-11-30");
        Member fam = family(f0);
        api.put(admin, "/api/v1/opening-balances", OpeningBalancesIT.body("2026-11-30", null, OpeningBalancesIT.row(f0, "500.00", null, null),
                OpeningBalancesIT.row(f1, "700.00", null, null))).andExpect(status().isOk());
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
        nts.process(society());
        day(LocalDate.of(2026, 12, 10));
        BillsApiSupport.addTenant(api, admin, f0, q, "2026-12-10");
        BillsApiSupport.addTenant(api, admin, f1, p, "2026-12-10");
        day(LocalDate.of(2027, 1, 1));
        run(YearMonth.of(2027, 1)); // three BILL_ISSUED requests stay PENDING: they join the batch
        day(LocalDate.of(2027, 1, 20));
        contactable(p, "pia.sec@example.com", true);
        contactable(q, "quin.sec@example.com", false);
        contactable(r, "raj.sec@example.com", true);
        contactable(s, "sia.sec@example.com", true);
        api.put(as(s), "/api/v1/me/notification-settings", "{\"preferences\":[{\"category\":\"BILLS_PAYMENTS\",\"channel\":\"EMAIL\",\"enabled\":false}]}")
                .andExpect(status().isOk());

        Map<String, NotificationRequest> mine = new LinkedHashMap<>();
        for (String f : List.of(f0, f1, f2)) {
            mine.put("sec:rem:" + f, NotificationRequest.of("DUES_REMINDER").key("sec:rem:" + f).flat(UUID.fromString(f)).source(Source.of(SourceKinds.FLAT_DUES, UUID.fromString(f)))
                    .recipients(RecipientRule.flatResidents(UUID.fromString(f), LinkRelation.OWNER, LinkRelation.TENANT, LinkRelation.FAMILY))
                    .value("society", Value.text("Sec Society")).build());
        }
        mine.put("sec:over:" + f1, NotificationRequest.of("DUES_OVERDUE").key("sec:over:" + f1).flat(UUID.fromString(f1)).source(Source.of(SourceKinds.FLAT_DUES, UUID.fromString(f1)))
                .recipients(RecipientRule.flatResidents(UUID.fromString(f1), LinkRelation.OWNER)).value("society", Value.text("Sec Society")).build());
        // what each request gets alone (the single-request path of the preview), before anything is processed
        Map<String, Map<UUID, String>> alone = new HashMap<>();
        Map<String, Map<UUID, Boolean>> emailAlone = new HashMap<>();
        SocietyContext.runAs(society(), () -> tx.execute(st -> {
            mine.forEach((k, req) -> {
                List<PreviewRecipient> got = notifications.preview(req);
                alone.put(k, got.stream().collect(Collectors.toMap(PreviewRecipient::memberId, x -> new TreeSet<>(x.relations().stream().map(Enum::name).toList()).toString())));
                emailAlone.put(k, got.stream().collect(Collectors.toMap(PreviewRecipient::memberId,
                        x -> x.channels().get(com.hsp.notification.api.Channel.EMAIL).willSend())));
            });
            mine.values().forEach(notifications::request);
            return null;
        }));
        assertThat(owner.queryForObject("select count(*) from notification_request where society_id = ? and status = 'PENDING'", Integer.class, society()))
                .as("seven requests wait for one batch").isEqualTo(7);
        nts.expandOnly(society());
        assertThat(output.getAll()).doesNotContain("processing them one by one");

        // Recipients and relations per request = alone
        for (String k : mine.keySet()) {
            Map<UUID, String> rows = new HashMap<>();
            owner.queryForList("select n.recipient_member_id, n.audience_relations, n.flat_id::text as flat from notification n join notification_request q on q.id = n.request_id "
                    + "where q.society_id = ? and q.request_key = ?", society(), k).forEach(row -> {
                        assertThat(row.get("flat")).isEqualTo(mine.get(k).flatId().toString());
                        rows.put((UUID) row.get("recipient_member_id"), "[" + row.get("audience_relations").toString().replace(",", ", ") + "]");
                    });
            assertThat(rows).as(k).isEqualTo(alone.get(k));
        }
        assertThat(alone.get("sec:rem:" + f0)).containsOnlyKeys(p.getId(), q.getId());
        assertThat(alone.get("sec:rem:" + f1)).containsOnlyKeys(p.getId(), r.getId());
        assertThat(alone.get("sec:rem:" + f1).get(p.getId())).isEqualTo("[TENANT]");
        assertThat(alone.get("sec:over:" + f1)).containsOnlyKeys(r.getId());
        assertThat(nts.inboxOf(fam.getId())).isEmpty();
        assertThat(nts.deliveriesOf(fam.getId())).isEmpty();

        // figures: each person's own "My dues" for that flat, never another's
        Map<String, String> owner0 = Map.of("p", myTotal(p, f0), "q", myTotal(q, f0));
        Map<String, String> flat1 = Map.of("p", myTotal(p, f1), "r", myTotal(r, f1));
        assertThat(owner0.get("p")).isNotEqualTo(owner0.get("q"));
        assertThat(flat1.get("p")).isNotEqualTo(flat1.get("r"));
        assertThat(body(p, "sec:rem:" + f0)).contains("are " + owner0.get("p") + ".");
        assertThat(body(q, "sec:rem:" + f0)).contains("are " + owner0.get("q") + ".").doesNotContain(owner0.get("p")).doesNotContain("500.00");
        assertThat(body(p, "sec:rem:" + f1)).contains("are " + flat1.get("p") + ".").doesNotContain(flat1.get("r")).doesNotContain("700.00");
        assertThat(body(r, "sec:rem:" + f1)).contains("are " + flat1.get("r") + ".");
        assertThat(body(s, "sec:rem:" + f2)).contains("are " + myTotal(s, f2) + ".");
        // January's BILL_ISSUED of the batch: the tenant who moved in on 10-Dec and the owners, each with his relation
        assertThat(owner.queryForList("select i.audience_relations from inbox_item i where i.recipient_member_id = ? and i.type = 'BILL_ISSUED' and i.flat_id = ?::uuid",
                String.class, p.getId(), f1)).containsExactly("TENANT");
        assertThat(owner.queryForList("select i.audience_relations from inbox_item i where i.recipient_member_id = ? and i.type = 'BILL_ISSUED' and i.flat_id = ?::uuid",
                String.class, p.getId(), f0)).as("December and January as the owner").hasSize(2).containsOnly("OWNER");

        // contact facts and Preferences per person: e-mail Delivery planned exactly as alone
        for (String k : mine.keySet()) {
            for (var e : emailAlone.get(k).entrySet()) {
                Map<String, Object> d = owner.queryForMap("select d.status, d.reason from delivery d join notification n on n.id = d.notification_id join notification_request q "
                        + "on q.id = n.request_id where q.society_id = ? and q.request_key = ? and d.recipient_member_id = ? and d.channel = 'EMAIL'", society(), k, e.getKey());
                assertThat(Set.of("QUEUED", "HELD").contains(d.get("status").toString())).as(k + " " + e.getKey() + " " + d).isEqualTo(e.getValue());
            }
        }
        assertThat(emailAlone.get("sec:rem:" + f0)).containsEntry(p.getId(), true).containsEntry(q.getId(), false);
        assertThat(emailAlone.get("sec:rem:" + f2)).containsEntry(s.getId(), false);
        assertThat(owner.queryForObject("select d.reason from delivery d join notification n on n.id = d.notification_id join notification_request q on q.id = n.request_id "
                + "where q.request_key = ? and q.society_id = ? and d.channel = 'EMAIL'", String.class, "sec:rem:" + f2, society())).isEqualTo("OFF_BY_YOU");
        assertThat(owner.queryForObject("select d.reason from delivery d join notification n on n.id = d.notification_id join notification_request q on q.id = n.request_id "
                + "where q.request_key = ? and q.society_id = ? and d.channel = 'EMAIL' and d.recipient_member_id = ?", String.class, "sec:rem:" + f0, society(), q.getId()))
                .isEqualTo("NO_CONFIRMED_EMAIL");
        // every row of this society's batch stays in this society
        assertThat(owner.queryForObject("select count(*) from notification n join notification_request q on q.id = n.request_id where q.society_id = ? and n.society_id <> q.society_id",
                Integer.class, society())).isZero();
    }

    private String body(Member m, String requestKey) {
        return owner.queryForObject("select i.body from inbox_item i join notification n on n.id = i.notification_id join notification_request q on q.id = n.request_id "
                + "where i.recipient_member_id = ? and q.request_key = ? and q.society_id = ?", String.class, m.getId(), requestKey, society());
    }

    // ------------------------------------------------------------------------------------------------ SEC-7 (fixed at T-END)

    /**
     * SEC-7 (Low): an owner of two flats gets a dues reminder for flat 1 (e-mail Queued), then sells flat 1 (owner link ended through the
     * API; he stays Active through flat 2). The Inbox item is hidden at once (BR-17, R-6a).
     * <p>TURNED ROUND ON PURPOSE (developer, T-END, Manager ruling E4 a; was {@code sec7_…IsStillSentAfterIt}, which recorded that the
     * e-mail still went out with status SENT): the Delivery worker now also checks the link the Notification was made for, so the queued
     * e-mail is Skipped {@code NO_LONGER_LINKED} and nothing reaches the e-mail sender. The push Held in quiet hours and the retry cases
     * are in {@code MoneyDeliveryLinkIT}.
     */
    @Test
    void sec7_aMoneyDeliveryQueuedBeforeTheOwnerLinkEndedIsSkippedAfterIt() throws Exception {
        society("SQ", 2, "1000.00", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), OFF);
        Member o = BillsApiSupport.person(login, admin, "Otto TwoFlats", Role.OWNER);
        flat = flats.get(0);
        addOwnerSince(o, "2026-11-30");
        flat = flats.get(1);
        addOwnerSince(o, "2026-11-30");
        flat = flats.get(0);
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
        nts.process(society());
        day(LocalDate.of(2026, 12, 20));
        contactable(o, "otto.sec@example.com", true);
        email.reset();
        email.setUp(true);
        api.post(admin, "/api/v1/flat-accounts/" + flat + "/reminder", key()).andExpect(status().isOk());
        Map<String, Object> mail = owner.queryForMap("select d.id, d.status, d.body from delivery d join notification n on n.id = d.notification_id where d.recipient_member_id = ? "
                + "and n.type = 'DUES_REMINDER' and d.channel = 'EMAIL'", o.getId());
        assertThat(mail.get("status")).isEqualTo("QUEUED");
        // the sale: the owner link of flat 1 ends through the API
        String details = api.get(admin, "/api/v1/flats/" + flat).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String link = JsonPath.<List<String>>read(details, "$.ownerHousehold.members[?(@.memberId == '" + o.getId() + "')].linkId").get(0);
        Object version = JsonPath.<List<Object>>read(details, "$.ownerHousehold.members[?(@.memberId == '" + o.getId() + "')].version").get(0);
        api.post(admin, "/api/v1/flats/" + flat + "/links/" + link + "/end", "{\"date\":\"2026-12-20\",\"version\":" + version + "}").andExpect(status().isOk());
        day(LocalDate.of(2026, 12, 21));
        assertThat(owner.queryForObject("select status from society_member where id = ?", String.class, o.getId())).isEqualTo("ACTIVE");
        String inbox = api.get(as(o), "/api/v1/me/inbox-items?size=100").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(inbox, "$.items[?(@.type == 'DUES_REMINDER')].id")).as("inbox: hidden after the sale (BR-17, R-6a)").isEmpty();

        nts.sendOnly(society());
        assertThat(owner.queryForMap("select status, reason from delivery where id = ?", mail.get("id")))
                .as("SEC-7: the e-mail about the sold flat does not go out").containsEntry("status", "SKIPPED").containsEntry("reason", "NO_LONGER_LINKED");
        assertThat(email.callsFor(o.getId())).as("nothing reached the e-mail sender").isEmpty();
        assertThat(mail.get("body").toString()).contains("SQ-1");
    }
}
