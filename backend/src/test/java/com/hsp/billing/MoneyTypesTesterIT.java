package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.billing.service.DuesReminderJob;
import com.hsp.common.money.InrFormat;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.PressAgain;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notification.NotificationTestSupport;
import com.hsp.people.entity.Member;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * TESTER (F-010 slice E round, design 10.2 to 10.4): the money types end to end through the real endpoints and hooks. Amounts per
 * Recipient equal his own "My dues and payments" in every Channel text (inbox, push Delivery, e-mail Delivery) for an owner with opening
 * dues and a tenant who moved in later; R-6a with real money items for a former owner who is now a tenant; never twice (parallel presses
 * of one flat with one and with many form keys, bulk twice in parallel in ten rounds, the job on two servers and the job next to a manual
 * reminder); the 24 h boundary to the second; hostile society names in every money text.
 */
class MoneyTypesTesterIT extends ResidentWorldSupport {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH);

    @Autowired NotificationTestSupport nts;
    @Autowired DuesReminderJob job;

    private UUID society() {
        return admin.society().getId();
    }

    /** More presses than may wait for the lock of the society press again (B-120). */
    private MockHttpServletResponse press(String flatId, String key) throws Exception {
        return PressAgain.answer(() -> api.post(admin, "/api/v1/flat-accounts/" + flatId + "/reminder", "{\"requestKey\":\"" + key + "\"}").andReturn().getResponse());
    }

    private String remind(String flatId, String key) throws Exception {
        return press(flatId, key).getContentAsString();
    }

    private int code(String flatId, String key) throws Exception {
        return press(flatId, key).getStatus();
    }

    private String myDues(Member m) throws Exception {
        return api.get(as(m), "/api/v1/my-dues").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private static String money(String json, String path) {
        return InrFormat.format(new BigDecimal(JsonPath.read(json, path).toString()));
    }

    private static String oldest(String json) {
        List<String> dates = JsonPath.read(json, "$.flats[0].dues[*].dueDate");
        return LocalDate.parse(dates.stream().sorted().findFirst().orElseThrow()).format(DAY);
    }

    private void relogin() {
        LoggedIn in = login.login(admin.member(), "WEB");
        admin = new LoggedIn(admin.society(), in.person(), in.member(), in.sessionId(), in.bearer());
    }

    private void contactable(Member m, String email) {
        owner.update("update person set email = ?, email_confirmed_at = now() where id = (select person_id from society_member where id = ?)", email, m.getId());
    }

    /** Every text one member got of one type: inbox title/body and each Delivery's channel, title, body. */
    private List<String> texts(Member m, String type) {
        List<String> out = new ArrayList<>();
        owner.queryForList("select title, body from inbox_item where recipient_member_id = ? and type = ?", m.getId(), type)
                .forEach(i -> out.add("IN_APP|" + i.get("title") + "|" + i.get("body")));
        owner.queryForList("select d.channel, d.title, d.body from delivery d join notification n on n.id = d.notification_id where d.recipient_member_id = ? and n.type = ?",
                m.getId(), type).forEach(d -> out.add(d.get("channel") + "|" + d.get("title") + "|" + d.get("body")));
        return out;
    }

    private int duesRequests(String flatId) {
        return owner.queryForObject("select count(*) from notification_request where society_id = ? and flat_id = ?::uuid and type in ('DUES_REMINDER','DUES_OVERDUE','DUES_DUE_SOON') "
                + "and (status = 'PENDING' or recipient_count > 0)", Integer.class, society(), flatId);
    }

    private void autoReminders(boolean on) {
        owner.update("delete from society_notification_settings where society_id = ?", society());
        owner.update("insert into society_notification_settings (id, society_id, created_at, created_by, updated_at, updated_by, auto_dues_reminders, due_soon_days, "
                + "overdue_repeat_days) values (?, ?, now(), 'test', now(), 'test', ?, 3, 3)", UUID.randomUUID(), society(), on);
    }

    /** A society of {@code n} flats, each with its own owner, with a December bill of 1,000.00 (due 16-Dec); clock on 17-Dec (overdue). */
    private List<Member> ownedFlats(String wing, int n) throws Exception {
        society(wing, n, "1000.00", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), OFF);
        List<Member> owners = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            Member m = BillsApiSupport.person(login, admin, "Owner " + wing + (i + 1), Role.OWNER);
            BillsApiSupport.addOwner(api, admin, flats.get(i), m);
            owners.add(m);
        }
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
        day(LocalDate.of(2026, 12, 17));
        return owners;
    }

    private static <T> List<T> parallel(int n, java.util.function.IntFunction<T> call) throws Exception {
        // own threads: the common pool has one thread on a two-core CI runner, so n tasks would never meet at the barrier
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(n);
        CyclicBarrier start = new CyclicBarrier(n);
        List<CompletableFuture<T>> all = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int k = i;
            all.add(CompletableFuture.supplyAsync(() -> {
                try {
                    start.await(20, TimeUnit.SECONDS);
                    return call.apply(k);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }, pool));
        }
        List<T> out = new ArrayList<>();
        for (CompletableFuture<T> f : all) {
            out.add(f.get(120, TimeUnit.SECONDS));
        }
        pool.shutdown();
        return out;
    }

    // ------------------------------------------------------------------------------------------------ amounts per Recipient

    /**
     * TC-14.4-T1, TC-14.5-T1 (design 10.2 check 1): opening dues 1,500.00 as on 30-Nov, December and January bills of 3,837.50, owner since
     * 30-Nov, tenant moved in on 20-Dec (sees January only). A reminder on 20-Jan: each person's inbox, push and e-mail text carry exactly
     * his own "My dues" total, overdue and oldest due date; the tenant's texts never carry the opening dues, the owner's total, December's
     * due date, or the words opening / advance / other.
     */
    @Test
    void ownerWithOpeningDuesAndLaterTenantGetTheirOwnFiguresInEveryChannel() throws Exception {
        society("QA", 1, "3837.50", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), OFF);
        flat = flats.get(0);
        newOwner = BillsApiSupport.person(login, admin, "Olive Owner", Role.OWNER);
        tenant = BillsApiSupport.person(login, admin, "Tejas Tenant", Role.TENANT);
        addOwnerSince(newOwner, "2026-11-30");
        api.put(admin, "/api/v1/opening-balances", OpeningBalancesIT.body("2026-11-30", null, OpeningBalancesIT.row(flat, "1500.00", null, null))).andExpect(status().isOk());
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
        day(LocalDate.of(2026, 12, 20));
        BillsApiSupport.addTenant(api, admin, flat, tenant, "2026-12-20");
        day(LocalDate.of(2027, 1, 1));
        run(YearMonth.of(2027, 1));
        day(LocalDate.of(2027, 1, 20));
        contactable(newOwner, "olive.qa@example.com");
        contactable(tenant, "tejas.qa@example.com");

        String od = myDues(newOwner);
        String td = myDues(tenant);
        assertThat(money(od, "$.flats[0].totalDues")).isEqualTo("₹9,175.00");
        assertThat(money(td, "$.flats[0].totalDues")).isEqualTo("₹3,837.50");
        assertThat(money(od, "$.flats[0].openingDues")).isEqualTo("₹1,500.00");

        String preview = api.get(admin, "/api/v1/flat-accounts/" + flat + "/reminder").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<Boolean>>read(preview, "$.recipients[*].email.willSend")).containsOnly(true);
        String sent = remind(flat, UUID.randomUUID().toString());
        assertThat(JsonPath.<Integer>read(sent, "$.recipients")).isEqualTo(2);
        nts.processAndSettle(society(), newOwner.getId());
        nts.processAndSettle(society(), tenant.getId());

        for (Member m : List.of(newOwner, tenant)) {
            String d = m == newOwner ? od : td;
            String total = money(d, "$.flats[0].totalDues");
            String overdue = money(d, "$.flats[0].overdueAmount");
            List<String> got = texts(m, "DUES_REMINDER");
            assertThat(got).as(m.getId() + " gets inbox, push and e-mail").hasSize(3);
            assertThat(got.stream().map(t -> t.substring(0, t.indexOf('|')))).containsExactlyInAnyOrder("IN_APP", "PUSH", "EMAIL");
            for (String t : got) {
                assertThat(t).as(t).contains(total);
                if (!t.startsWith("PUSH")) {
                    // the push body may be shortened to its limit; inbox and e-mail carry the whole wording
                    assertThat(t).as(t).contains("Of this, " + overdue + " is overdue.").contains("The oldest unpaid due date is " + oldest(d) + ".");
                }
            }
        }
        String tenantAll = String.join("\n", texts(tenant, "DUES_REMINDER"));
        assertThat(tenantAll).doesNotContain("1,500.00").doesNotContain("9,175.00").doesNotContain("5,337.50").doesNotContain("7,675.00")
                .doesNotContain("16-Dec-2026").doesNotContainIgnoringCase("opening").doesNotContainIgnoringCase("advance").doesNotContainIgnoringCase("other dues");
        // the stored request keeps no figure once DONE (OBS-2, ruling 4e): the Values are per Recipient and gone
        assertThat(owner.queryForObject("select placeholder_values::text from notification_request where society_id = ? and type = 'DUES_REMINDER'", String.class, society()))
                .doesNotContain("9175").doesNotContain("3837");
        // the BILL_ISSUED of December went to the owner only; January's to both (bill visibility from move-in)
        assertThat(texts(tenant, "BILL_ISSUED").stream().filter(t -> t.startsWith("IN_APP")).toList()).hasSize(1).allMatch(t -> t.contains("Jan"));
        assertThat(texts(newOwner, "BILL_ISSUED").stream().filter(t -> t.startsWith("IN_APP")).toList()).hasSize(2);

        // a payment on the same day changes both figures; the next reminder (24 h later) follows the new "My dues" of each
        pay(flat, "4000.00", "UPI0000QA001");
        nts.process(society());
        day(LocalDate.of(2027, 1, 22));
        String od2 = myDues(newOwner);
        String td2 = myDues(tenant);
        remind(flat, UUID.randomUUID().toString());
        assertThat(nts.inboxOf(newOwner.getId()).stream().filter(i -> "DUES_REMINDER".equals(i.get("type"))).findFirst().orElseThrow().get("body").toString())
                .contains(money(od2, "$.flats[0].totalDues"));
        assertThat(nts.inboxOf(tenant.getId()).stream().filter(i -> "DUES_REMINDER".equals(i.get("type"))).findFirst().orElseThrow().get("body").toString())
                .contains(money(td2, "$.flats[0].totalDues"));
        // PAYMENT_RECORDED: the tenant may see a payment made after his move-in (F-005), with the amount and the receipt
        assertThat(texts(tenant, "PAYMENT_RECORDED")).isNotEmpty().allMatch(t -> t.contains("₹4,000.00"));
    }

    /**
     * TC-R6a-T1 (ruling 4a, real money types): Omar owns the flat and gets December's BILL_ISSUED and a reminder with owner figures; he
     * sells (owner link ended), the buyer owns it, Omar rents it from 10-Dec. As a tenant he sees January's bill and his tenant reminder,
     * never the items of his owner time (list, count, item, read); the buyer never sees Omar's items; nothing is deleted.
     */
    @Test
    void formerOwnerNowTenantSeesOnlyTheMoneyItemsOfHisTenantTime() throws Exception {
        society("QR", 1, "2000.00", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), OFF);
        flat = flats.get(0);
        Member omar = BillsApiSupport.person(login, admin, "Omar Owner", Role.OWNER);
        addOwnerSince(omar, "2026-11-30");
        api.put(admin, "/api/v1/opening-balances", OpeningBalancesIT.body("2026-11-30", null, OpeningBalancesIT.row(flat, "777.00", null, null))).andExpect(status().isOk());
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
        day(LocalDate.of(2026, 12, 2));
        remind(flat, UUID.randomUUID().toString());
        nts.process(society());
        assertThat(texts(omar, "DUES_REMINDER").get(0)).contains("₹2,777.00");
        // the sale on 5-Dec, the rent from 10-Dec
        day(LocalDate.of(2026, 12, 5));
        owner.update("update flat_link set moved_out_on = date '2026-12-05', end_reason = 'TRANSFER' where flat_id = ?::uuid and member_id = ? and moved_out_on is null", flat, omar.getId());
        Member buyer = BillsApiSupport.person(login, admin, "Bina Buyer", Role.OWNER);
        addOwnerSince(buyer, "2026-12-05");
        day(LocalDate.of(2026, 12, 10));
        BillsApiSupport.addTenant(api, admin, flat, omar, "2026-12-10");
        day(LocalDate.of(2027, 1, 1));
        run(YearMonth.of(2027, 1));
        day(LocalDate.of(2027, 1, 2));
        remind(flat, UUID.randomUUID().toString());
        nts.process(society());

        LoggedIn omarNow = as(omar);
        String list = api.get(omarNow, "/api/v1/me/inbox-items?size=100").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<String> types = JsonPath.read(list, "$.items[*].type");
        assertThat(types).as("tenant time: January's bill and the tenant reminder only").containsExactlyInAnyOrder("BILL_ISSUED", "DUES_REMINDER");
        assertThat(list).contains("₹2,000.00").doesNotContain("2,777.00").doesNotContain("Dec 2026").doesNotContain("December");
        api.get(omarNow, "/api/v1/me/inbox-items/unread-count").andExpect(jsonPath("$.count").value(2));
        List<Map<String, Object>> ownerTime = owner.queryForList("select id from inbox_item where recipient_member_id = ? and audience_relations = 'OWNER'", omar.getId());
        assertThat(ownerTime).hasSize(2);
        for (Map<String, Object> i : ownerTime) {
            api.get(omarNow, "/api/v1/me/inbox-items/" + i.get("id")).andExpect(status().isNotFound());
            api.post(omarNow, "/api/v1/me/inbox-items/" + i.get("id") + "/read", "").andExpect(status().isNotFound());
        }
        api.post(omarNow, "/api/v1/me/inbox-items/read-all", "").andReturn();
        assertThat(owner.queryForObject("select count(*) from inbox_item where recipient_member_id = ? and audience_relations = 'OWNER' and read_at is not null", Integer.class,
                omar.getId())).as("read-all does not touch hidden owner-time items").isZero();
        String buyerList = api.get(as(buyer), "/api/v1/me/inbox-items?size=100").andReturn().getResponse().getContentAsString();
        // never Omar's owner-time items; the buyer's own reminder carries his own "My dues" (an owner since 5-Dec sees the open December bill and the
        // opening dues, F-005 AC-15.4 and AC-16.1), not Omar's tenant figures
        assertThat(buyerList).doesNotContain("are ₹2,777.00.").doesNotContain("Dec 2026").contains("are " + money(myDues(buyer), "$.flats[0].totalDues") + ".");
        assertThat(owner.queryForObject("select count(*) from inbox_item where recipient_member_id = ?", Integer.class, omar.getId())).as("nothing deleted").isEqualTo(4);
    }

    // ------------------------------------------------------------------------------------------------ never twice

    /**
     * TC-14.6-T1 / TC-15.4-T1 (ten flats = ten rounds): ten presses at once with one form key (double click, two tabs) give ten equal
     * answers and one reminder; ten presses at once with ten form keys give exactly one 200 and nine 429, and one reminder.
     */
    @Test
    void parallelPressesOfOneFlatSendOneReminder() throws Exception {
        List<Member> owners = ownedFlats("QP", 10);
        for (int r = 0; r < 5; r++) {
            String f = flats.get(r);
            String key = UUID.randomUUID().toString();
            List<String> answers = parallel(10, i -> {
                try {
                    return remind(f, key);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
            assertThat(answers.stream().map(a -> JsonPath.<String>read(a, "$.sentAt")).distinct()).as("round " + r).hasSize(1);
            assertThat(answers.stream().map(a -> JsonPath.<Integer>read(a, "$.recipients"))).containsOnly(1);
            assertThat(duesRequests(f)).isEqualTo(1);
        }
        for (int r = 5; r < 10; r++) {
            String f = flats.get(r);
            List<Integer> codes = parallel(10, i -> {
                try {
                    return code(f, UUID.randomUUID().toString());
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
            assertThat(codes).as("round " + r).containsOnlyOnce(200).filteredOn(c -> c != 200).containsOnly(429);
            assertThat(duesRequests(f)).isEqualTo(1);
        }
        for (Member m : owners) {
            assertThat(nts.inboxOf(m.getId()).stream().filter(i -> "DUES_REMINDER".equals(i.get("type")))).hasSize(1);
        }
        assertThat(owner.queryForObject("select count(*) from audit_log where society_id = ? and action = 'DUES_REMINDER_SENT'", Integer.class, society())).isEqualTo(10);
    }

    /**
     * TC-15.4-T2 (design 10.4, ten rounds each): bulk pressed twice at the same time with the same form key, and with different form keys.
     * Each round on a new day (more than 24 h later): every flat gets exactly one reminder per round, the two answers agree on the total.
     * B-004: a press that comes while the other one is sending is answered REMINDERS_BUSY at once; pressed again it gives what it gave before.
     */
    @Test
    void bulkTwiceInParallelTenRoundsEachNoFlatTwice() throws Exception {
        ownedFlats("QB", 4);
        for (int r = 0; r < 20; r++) {
            day(LocalDate.of(2026, 12, 17).plusDays(2L * r));
            boolean sameKey = r < 10;
            String shared = UUID.randomUUID().toString();
            List<String> answers = parallel(2, i -> {
                try {
                    return press(sameKey ? shared : UUID.randomUUID().toString());
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
            assertThat(answers).as("round " + r + ": one of the two is sent").anyMatch(a -> !a.startsWith("BUSY "));
            for (int i = 0; i < 2; i++) {
                if (answers.get(i).startsWith("BUSY ")) {
                    answers.set(i, press(answers.get(i).substring(5)));
                }
            }
            List<Integer> reminded = answers.stream().map(a -> JsonPath.<Integer>read(a, "$.flatsReminded")).toList();
            if (sameKey) {
                assertThat(reminded).as("round " + r).containsExactly(4, 4);
            } else {
                assertThat(reminded).as("round " + r).containsExactlyInAnyOrder(4, 0);
            }
            assertThat(owner.queryForObject("select count(*) from notification_request where society_id = ? and type = 'DUES_REMINDER' and recipient_count > 0", Integer.class,
                    society())).as("round " + r).isEqualTo(4 * (r + 1));
        }
        assertThat(owner.queryForObject("select count(*) from (select flat_id, created_at::date from notification_request where society_id = ? and type = 'DUES_REMINDER' "
                + "group by 1, 2 having count(*) > 1) d", Integer.class, society())).isZero();
    }

    /** The answer of a bulk send, or {@code BUSY <key>} when another one of the society was running. */
    private String press(String key) throws Exception {
        var answer = api.post(admin, "/api/v1/dues/reminders", "{\"requestKey\":\"" + key + "\"}").andReturn().getResponse();
        if (answer.getStatus() == 409) {
            assertThat((String) JsonPath.read(answer.getContentAsString(), "$.code")).isEqualTo("REMINDERS_BUSY");
            return "BUSY " + key;
        }
        assertThat(answer.getStatus()).isEqualTo(200);
        return answer.getContentAsString();
    }

    /**
     * TC-16.4-T1: the job on two servers at the same time (ten rounds = ten days, overdue every 3 days) and a manual reminder pressed while
     * the job runs: no flat gets two Dues reminders within 24 h, the job writes each day's keys once.
     */
    @Test
    void jobOnTwoServersAndAManualReminderDuringTheJobNeverDoubleUp() throws Exception {
        ownedFlats("QJ", 3);
        autoReminders(true);
        for (int d = 0; d < 10; d++) {
            day(LocalDate.of(2026, 12, 17).plusDays(d));
            clock.advance(Duration.ofHours(-2)); // 10:00 IST
            String f0 = flats.get(0);
            List<Integer> results = parallel(3, i -> {
                if (i == 2) {
                    try {
                        return code(f0, UUID.randomUUID().toString()) == 200 ? 100 : 0;
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                }
                return job.runOnce().getOrDefault(society(), 0);
            });
            assertThat(results.subList(0, 2)).as("day " + d + ": no society failed").doesNotContain(-1);
        }
        // per flat: never two Dues requests that reached somebody (or wait) within 24 h
        Integer close = owner.queryForObject("select count(*) from notification_request a join notification_request b on a.flat_id = b.flat_id and a.id <> b.id "
                + "and b.created_at > a.created_at and b.created_at < a.created_at + interval '24 hours' where a.society_id = ? "
                + "and a.type in ('DUES_REMINDER','DUES_OVERDUE','DUES_DUE_SOON') and b.type in ('DUES_REMINDER','DUES_OVERDUE','DUES_DUE_SOON') "
                + "and (a.status = 'PENDING' or a.recipient_count > 0) and (b.status = 'PENDING' or b.recipient_count > 0)", Integer.class, society());
        assertThat(close).isZero();
        // flats 2 and 3 (nobody presses for them): the job's rhythm, every 3 days from the first overdue day
        for (String f : flats.subList(1, 3)) {
            assertThat(owner.queryForList("select request_key from notification_request where society_id = ? and flat_id = ?::uuid and type = 'DUES_OVERDUE' order by created_at",
                    String.class, society(), f)).containsExactly("flat:" + f + ":2026-12-17", "flat:" + f + ":2026-12-20", "flat:" + f + ":2026-12-23", "flat:" + f + ":2026-12-26");
        }
    }

    // ------------------------------------------------------------------------------------------------ 24 h boundary

    /** TC-14.6-T2: one second before 24 h the press is refused with the exact next time; at 24 h it goes. */
    @Test
    void theTwentyFourHourRuleToTheSecond() throws Exception {
        ownedFlats("QT", 1);
        String sent = remind(flats.get(0), UUID.randomUUID().toString());
        Instant at = Instant.parse(JsonPath.read(sent, "$.sentAt"));
        clock.advance(Duration.between(clock.instant(), at.plus(Duration.ofHours(24)).minusSeconds(1)));
        relogin();
        String refused = api.post(admin, "/api/v1/flat-accounts/" + flats.get(0) + "/reminder", "{\"requestKey\":\"" + UUID.randomUUID() + "\"}")
                .andExpect(status().isTooManyRequests()).andReturn().getResponse().getContentAsString();
        assertThat(Instant.parse(JsonPath.read(refused, "$.retryAt"))).isEqualTo(at.plus(Duration.ofHours(24)));
        assertThat(JsonPath.<Integer>read(refused, "$.retryAfterSeconds")).isBetween(1, 2);
        String p = api.get(admin, "/api/v1/flat-accounts/" + flats.get(0) + "/reminder").andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<Boolean>read(p, "$.canSend")).isFalse();
        clock.advance(Duration.ofSeconds(2));
        assertThat(code(flats.get(0), UUID.randomUUID().toString())).isEqualTo(200);
    }

    // ------------------------------------------------------------------------------------------------ 500 cap

    /** TC-15.3-T1: exactly 500 flats in the list is allowed (preview and send, one owner each), 501 is refused (dev test). Times logged. */
    @Test
    void exactlyFiveHundredFlatsAreAllowedAndAllReminded() throws Exception {
        admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        api = new PaymentsApi(mvc);
        UUID s = society();
        String audit = "created_at, created_by, updated_at, updated_by";
        String now = "now(), 'test', now(), 'test'";
        UUID wing = UUID.randomUUID();
        owner.update("insert into wing (id, society_id, " + audit + ", code) values (?, ?, " + now + ", 'QF')", wing, s);
        owner.update("insert into flat (id, society_id, " + audit + ", wing_id, number, floor, type, use, area, owner_lives_here) select gen_random_uuid(), ?, " + now
                + ", ?, g::text, 1, 'TWO_BHK', 'RESIDENTIAL', 850.00, true from generate_series(1, 500) g", s, wing);
        UUID run = UUID.randomUUID();
        owner.update("insert into bill_run (id, society_id, " + audit + ", billing_month, trigger_kind, started_at, finished_at, status, bills_made, total) values (?, ?, " + now
                + ", date '2026-11-01', 'SYSTEM', now(), now(), 'DONE', 500, 1000)", run, s);
        owner.update("insert into bill (id, society_id, " + audit + ", bill_run_id, flat_id, wing_id, flat_label, flat_use, area, area_basis, billing_month, financial_year, number_in_year,"
                + " bill_number, bill_date, due_date, billed_to, total) select gen_random_uuid(), ?, " + now + ", ?, f.id, ?, 'QF-' || f.number, 'RESIDENTIAL', 850.00, 'CARPET',"
                + " date '2026-11-01', '2026-27', f.number::int, '2026-27/' || lpad(f.number, 6, '0'), date '2026-11-01', date '2026-11-16', ARRAY[]::varchar[], 500.00"
                + " from flat f where f.society_id = ?", s, run, wing, s);
        owner.update("insert into flat_due (id, society_id, " + audit + ", flat_id, kind, bill_id, bill_number, due_date, charges, outstanding) select gen_random_uuid(), ?, " + now
                + ", b.flat_id, 'BILL', b.id, b.bill_number, b.due_date, 500.00, 500.00 from bill b where b.society_id = ?", s, s);
        // one owner per flat (one person owning all 500 would also do, but 500 people is the real case)
        OwnerJdbc.together(owner, () -> {
            owner.update("insert into person (id, " + audit + ", name, mobile, email) select gen_random_uuid(), " + now + ", 'QF Owner ' || f.number, '+91' || (6400000000 + f.number::bigint), "
                    + "'t' || (6400000000 + f.number::bigint) || '@example.in' "
                    + "from flat f where f.society_id = ?", s);
            owner.update("insert into society_member (id, society_id, " + audit + ", person_id, roles, status, invited_at, roles_follow_links) select gen_random_uuid(), ?, " + now
                    + ", p.id, ARRAY['OWNER']::varchar[], 'ACTIVE', now(), true from person p where p.mobile between '+916400000001' and '+916400000500' and p.name like 'QF Owner %'", s);
        });
        owner.update("insert into flat_link (id, society_id, " + audit + ", flat_id, member_id, relation, household, is_primary, moved_in_on) select gen_random_uuid(), ?, " + now
                + ", f.id, m.id, 'OWNER', 'OWNER', true, date '2020-01-01' from flat f join person p on p.name = 'QF Owner ' || f.number join society_member m on m.person_id = p.id "
                + "and m.society_id = ? where f.society_id = ?", s, s, s);
        long t0 = System.nanoTime();
        api.post(admin, "/api/v1/dues/reminders/preview", "{}").andExpect(status().isOk()).andExpect(jsonPath("$.flatsInList").value(500))
                .andExpect(jsonPath("$.flatsToRemind").value(500)).andExpect(jsonPath("$.people").value(500));
        long previewMs = (System.nanoTime() - t0) / 1_000_000;
        long t1 = System.nanoTime();
        api.post(admin, "/api/v1/dues/reminders", "{\"requestKey\":\"" + UUID.randomUUID() + "\"}").andExpect(status().isOk()).andExpect(jsonPath("$.flatsReminded").value(500))
                .andExpect(jsonPath("$.people").value(500));
        long sendMs = (System.nanoTime() - t1) / 1_000_000;
        System.out.println("MoneyTypesTesterIT: 500 flats bulk preview " + previewMs + " ms, send " + sendMs + " ms");
        assertThat(owner.queryForObject("select count(*) from inbox_item where society_id = ? and type = 'DUES_REMINDER'", Integer.class, s)).isEqualTo(500);
        assertThat(owner.queryForObject("select count(*) from audit_log where society_id = ? and action = 'DUES_REMINDER_SENT'", Integer.class, s)).isEqualTo(1);
    }

    // ------------------------------------------------------------------------------------------------ hostile society name

    /**
     * TC-3.1-E1 (design 10.2 check 4 with money types): a society name with U+202E, a zero-width space, a line break, {@code $1}, a
     * placeholder and HTML; a reminder, a bill and a payment: no title has a line break, no text has the format characters, the
     * placeholder-looking text stays plain text and is not filled in, HTML stays text in the stored body.
     */
    @Test
    void aHostileSocietyNameIsSafeInEveryMoneyText() throws Exception {
        ownedFlats("QH", 1);
        String hostile = "Evil\u202Egnp.exe\u200B Soc\r\nBcc: x@y.z $1 {flat} {total} <b>bold</b>";
        owner.update("update society set name = ? where id = ?", hostile, society());
        remind(flats.get(0), UUID.randomUUID().toString());
        pay(flats.get(0), "100.00", "UPI0000QH001");
        nts.process(society());
        List<Map<String, Object>> rows = owner.queryForList("select 'inbox' as w, title, body from inbox_item where society_id = ? union all "
                + "select d.channel, d.title, d.body from delivery d where d.society_id = ?", society(), society());
        assertThat(rows).isNotEmpty();
        for (Map<String, Object> r : rows) {
            String title = String.valueOf(r.get("title"));
            String body = String.valueOf(r.get("body"));
            assertThat(title).as(r.toString()).doesNotContain("\r").doesNotContain("\n").doesNotContain("\u2028");
            for (String t : List.of(title, body)) {
                assertThat(t).as(r.toString()).doesNotContain("\u202E").doesNotContain("\u200B").doesNotContain("\u0000");
            }
        }
        String reminder = owner.queryForObject("select body from inbox_item where society_id = ? and type = 'DUES_REMINDER'", String.class, society());
        assertThat(reminder).contains("$1").contains("{flat}").contains("{total}").contains("<b>bold</b>").contains("₹1,000.00");
    }
}
