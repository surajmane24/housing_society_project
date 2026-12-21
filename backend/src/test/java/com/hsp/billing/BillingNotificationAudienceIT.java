package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.money.InrFormat;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.notification.NotificationTestSupport;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Source;
import com.hsp.notification.api.SourceKinds;
import com.hsp.notification.api.Value;
import com.hsp.people.entity.Member;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * F-010 slice E, T-E1 (design 5.8, C-3, BR-5, BR-6, AC-14.4, AC-14.5, AC-17.7, AC-4.6): the money types reach only the Owners and
 * Tenants who may see the item, each with the figures of his own "My dues and payments"; a tenant never sees opening dues or bills
 * from before his move-in; family members never get one; the society switches apply; "Open" follows the billing screens. Written
 * before {@code BillingNotificationAudience} (test first, design 10.2). The requests are made directly; the hooks come with T-E2.
 */
class BillingNotificationAudienceIT extends ResidentWorldSupport {

    @Autowired NotificationService notifications;
    @Autowired NotificationTestSupport nts;
    @Autowired TransactionTemplate tx;

    private UUID society() {
        return admin.society().getId();
    }

    private void request(String type, String key, Source source, Map<String, Value> values) {
        UUID f = UUID.fromString(flat);
        SocietyContext.runAs(society(), () -> tx.execute(s -> {
            NotificationRequest.Builder b = NotificationRequest.of(type).key(key).flat(f).source(source)
                    .recipients(RecipientRule.flatResidents(f, LinkRelation.OWNER, LinkRelation.TENANT, LinkRelation.FAMILY));
            values.forEach(b::value);
            return notifications.request(b.build());
        }));
        nts.process(society());
    }

    private void reminder(String type, String key) {
        request(type, key, Source.of(SourceKinds.FLAT_DUES, UUID.fromString(flat)), Map.of("society", Value.text("Green Park")));
    }

    /**
     * The member's Inbox items of this test's own requests (keys {@code t:...}), newest first. Since T-E2 the bill runs and payments of the
     * set-up make their own BILL_ISSUED and PAYMENT_* items (MoneyHooksIT); {@link #everything} still reads all of them.
     */
    private List<Map<String, Object>> inbox(Member m) {
        return owner.queryForList("select i.id, i.type, i.title, i.body from inbox_item i join notification n on n.id = i.notification_id "
                + "join notification_request r on r.id = n.request_id where i.recipient_member_id = ? and r.request_key like 't:%' "
                + "order by i.created_at desc, i.id desc", m.getId());
    }

    private Member family() throws Exception {
        Member fam = BillsApiSupport.person(login, admin, "Fay Family", Role.FAMILY_MEMBER);
        api.post(admin, "/api/v1/flats/" + flat + "/family", "{\"household\":\"OWNER\",\"person\":" + BillingApi.existing(fam.getId())
                + ",\"familyRelation\":\"SPOUSE\"}").andExpect(status().isCreated());
        return fam;
    }

    private String myDues(Member m) throws Exception {
        return api.get(as(m), "/api/v1/my-dues").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private static String money(String json, String path) {
        Object o = JsonPath.read(json, path);
        return o == null ? null : InrFormat.format(new BigDecimal(o.toString()));
    }

    private String relations(Map<String, Object> item) {
        return owner.queryForObject("select audience_relations from inbox_item where id = ?", String.class, item.get("id"));
    }

    /** Every text a member got (Inbox and every Delivery), for "nothing more than his own figures" checks. */
    private String everything(Member m) {
        StringBuilder all = new StringBuilder();
        inbox(m).forEach(i -> all.append(i.get("title")).append('\n').append(i.get("body")).append('\n'));
        nts.deliveriesOf(m.getId()).forEach(d -> all.append(d.get("title")).append('\n').append(d.get("body")).append('\n'));
        return all.toString();
    }

    @Test
    void eachRecipientGetsTheFiguresOfHisOwnMyDues() throws Exception {
        residentWorld("NA");
        Member fam = family();
        // January open again: the owner sees January and February, the tenant (moved in 15-Jan) only February (MyDuesIT.tenant)
        reverse(payD);
        reverse(payC);
        reverse(payB);
        String ownerDues = myDues(newOwner);
        String tenantDues = myDues(tenant);
        String ownerTotal = money(ownerDues, "$.flats[0].totalDues");
        String tenantTotal = money(tenantDues, "$.flats[0].totalDues");
        assertThat(ownerTotal).isEqualTo("₹7,687.02");
        assertThat(tenantTotal).isEqualTo("₹3,849.52");

        reminder("DUES_REMINDER", "t:flat:" + flat + ":1");
        List<Map<String, Object>> mine = inbox(newOwner);
        assertThat(mine).hasSize(1);
        String ownerBody = (String) mine.get(0).get("body");
        assertThat(ownerBody).contains("Green Park").contains("NA-1").contains(ownerTotal).contains("Of this, " + money(ownerDues, "$.flats[0].overdueAmount") + " is overdue.")
                .contains("The oldest unpaid due date is 16-Jan-2027.");
        assertThat(relations(mine.get(0))).isEqualTo("OWNER");

        List<Map<String, Object>> his = inbox(tenant);
        assertThat(his).hasSize(1);
        String tenantBody = (String) his.get(0).get("body");
        // his February is not overdue on 2-Feb: no overdue line; nothing of January or of the owner's figures (AC-14.5)
        assertThat(tenantBody).contains(tenantTotal).doesNotContain("Of this").contains("The oldest unpaid due date is 16-Feb-2027.");
        assertThat(everything(tenant)).doesNotContain(ownerTotal).doesNotContain("16-Jan-2027").doesNotContain("Other");
        assertThat(relations(his.get(0))).isEqualTo("TENANT");

        // AC-17.7: a family member never gets a money Notification, even when the rule names FAMILY
        assertThat(inbox(fam)).isEmpty();
        assertThat(nts.deliveriesOf(fam.getId())).isEmpty();

        // DUES_OVERDUE: overdue as each Recipient sees it (AC-16.2): the owner has an overdue January, the tenant has nothing overdue
        reminder("DUES_OVERDUE", "t:flat:" + flat + ":2");
        assertThat(inbox(newOwner)).hasSize(2);
        assertThat(inbox(tenant)).hasSize(1);
        assertThat(nts.request(society(), "DUES_OVERDUE", "t:flat:" + flat + ":2").get("recipient_count")).isEqualTo(1);

        // the Inbox API shows the same text and "Open" leads to the flat's dues while the link is current (AC-4.6)
        String id = mine.get(0).get("id").toString();
        api.get(as(newOwner), "/api/v1/me/inbox-items/" + id).andExpect(status().isOk()).andExpect(jsonPath("$.source.kind").value("FLAT_DUES"))
                .andExpect(jsonPath("$.source.available").value(true));
    }

    @Test
    void aTenantNeverSeesOpeningDuesAndNobodyWithNothingToPayGetsAReminder() throws Exception {
        society("NB", 1, "3837.50", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), interest("12.00", 0));
        flat = flats.get(0);
        newOwner = BillsApiSupport.person(login, admin, "Nina Owner", Role.OWNER);
        tenant = BillsApiSupport.person(login, admin, "Tara Tenant", Role.TENANT);
        addOwnerSince(newOwner, "2026-11-30");
        BillsApiSupport.addTenant(api, admin, flat, tenant, "2026-11-30");
        api.put(admin, "/api/v1/opening-balances", OpeningBalancesIT.body("2026-11-30", null, OpeningBalancesIT.row(flat, "800.00", null, null))).andExpect(status().isOk());
        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12));
        day(LocalDate.of(2026, 12, 2));
        String ownerTotal = money(myDues(newOwner), "$.flats[0].totalDues");
        String tenantTotal = money(myDues(tenant), "$.flats[0].totalDues");
        assertThat(ownerTotal).isEqualTo("₹4,637.50");
        assertThat(tenantTotal).isEqualTo("₹3,837.50");

        reminder("DUES_REMINDER", "t:flat:" + flat + ":o1");
        assertThat((String) inbox(newOwner).get(0).get("body")).contains(ownerTotal).contains("Of this, ₹800.00 is overdue.");
        assertThat((String) inbox(tenant).get(0).get("body")).contains(tenantTotal).doesNotContain("Of this");
        assertThat(everything(tenant)).doesNotContain("800.00").doesNotContain("4,637.50");

        // 3,837.50 paid: the opening dues go first (oldest first), so the tenant still owes 800.00 of December and the owner 800.00 too
        pay(flat, "3837.50", "UPI00000NB1");
        reminder("DUES_REMINDER", "t:flat:" + flat + ":o2");
        String tenantNow = money(myDues(tenant), "$.flats[0].totalDues");
        assertThat((String) inbox(tenant).get(0).get("body")).contains(tenantNow);
        assertThat((String) inbox(newOwner).get(0).get("body")).contains(money(myDues(newOwner), "$.flats[0].totalDues"));
        // all paid: nobody has anything to pay and nobody gets a reminder (AC-14.4, AC-16.6)
        pay(flat, "800.00", "UPI00000NB2");
        assertThat(money(myDues(tenant), "$.flats[0].totalDues")).isEqualTo("₹0.00");
        assertThat(money(myDues(newOwner), "$.flats[0].totalDues")).isEqualTo("₹0.00");
        reminder("DUES_REMINDER", "t:flat:" + flat + ":o3");
        assertThat(nts.request(society(), "DUES_REMINDER", "t:flat:" + flat + ":o3").get("recipient_count")).isEqualTo(0);
        assertThat(inbox(tenant)).hasSize(2);
        assertThat(inbox(newOwner)).hasSize(2);
    }

    @Test
    void theSocietySwitchesApply() throws Exception {
        residentWorld("NC");
        // tenants left out: only the owner
        owner.update("insert into society_notification_settings (id, society_id, created_at, created_by, updated_at, updated_by, tenants_included, "
                + "resident_bill_payment) values (?, ?, now(), 'test', now(), 'test', false, true)", UUID.randomUUID(), society());
        reminder("DUES_REMINDER", "t:flat:" + flat + ":s1");
        assertThat(inbox(newOwner)).hasSize(1);
        assertThat(inbox(tenant)).isEmpty();
        // resident bill and payment messages off: nobody gets BILL_ISSUED, a reminder still goes (only TENANTS applies to it)
        owner.update("update society_notification_settings set tenants_included = true, resident_bill_payment = false where society_id = ?", society());
        String feb = billId(flat, YearMonth.of(2027, 2));
        request("BILL_ISSUED", "t:bill:" + feb, Source.of(SourceKinds.BILL, UUID.fromString(feb)), billValues());
        assertThat(nts.request(society(), "BILL_ISSUED", "t:bill:" + feb).get("recipient_count")).isEqualTo(0);
        reminder("DUES_REMINDER", "t:flat:" + flat + ":s2");
        assertThat(inbox(tenant)).hasSize(1);
    }

    private static Map<String, Value> billValues() {
        return Map.of("month", Value.month(YearMonth.of(2027, 2)), "total", Value.money(new BigDecimal("3849.52")), "dueDate", Value.date(LocalDate.of(2027, 2, 16)));
    }

    @Test
    void billsAndPaymentsReachOnlyThoseWhoMaySeeThem() throws Exception {
        residentWorld("ND");
        Member fam = family();
        // February bill (1-Feb): owner and tenant
        String feb = billId(flat, YearMonth.of(2027, 2));
        request("BILL_ISSUED", "t:bill:" + feb, Source.of(SourceKinds.BILL, UUID.fromString(feb)), billValues());
        assertThat(inbox(newOwner)).hasSize(1);
        assertThat(inbox(tenant)).hasSize(1);
        assertThat(inbox(fam)).isEmpty();
        // December bill (before the tenant moved in): never the tenant (BR-6)
        String dec = billId(flat, YearMonth.of(2026, 12));
        request("BILL_ISSUED", "t:bill:" + dec, Source.of(SourceKinds.BILL, UUID.fromString(dec)), billValues());
        assertThat(inbox(tenant)).hasSize(1);
        // payment D (2-Feb): both; payment A (10-Dec, before the tenant): never the tenant
        Map<String, Value> pay = Map.of("amount", Value.money(new BigDecimal("2337.50")), "receiptNumber", Value.text("R-1"));
        request("PAYMENT_RECORDED", "t:payment:" + payD, Source.of(SourceKinds.PAYMENT, UUID.fromString(payD)), pay);
        assertThat(inbox(tenant)).hasSize(2);
        request("PAYMENT_RECORDED", "t:payment:" + payA, Source.of(SourceKinds.PAYMENT, UUID.fromString(payA)), pay);
        assertThat(inbox(tenant)).hasSize(2);
        assertThat(inbox(fam)).isEmpty();
        // "Open" of the tenant's bill item is available; for a bill that does not exist any more it is not (AC-4.6)
        String billItem = inbox(tenant).stream().filter(i -> "BILL_ISSUED".equals(i.get("type"))).findFirst().orElseThrow().get("id").toString();
        LoggedIn t = as(tenant);
        api.get(t, "/api/v1/me/inbox-items/" + billItem).andExpect(jsonPath("$.source.kind").value("BILL")).andExpect(jsonPath("$.source.available").value(true));
        owner.update("update inbox_item set source_id = ? where id = ?::uuid", UUID.randomUUID(), billItem);
        api.get(t, "/api/v1/me/inbox-items/" + billItem).andExpect(jsonPath("$.source.available").value(false));
    }

    @Test
    void aMoneyTypeWithoutAFlatReachesNobody() throws Exception {
        residentWorld("NE");
        SocietyContext.runAs(society(), () -> tx.execute(s -> notifications.request(NotificationRequest.of("DUES_REMINDER").key("t:noflat:1")
                .recipients(RecipientRule.persons(newOwner.getId(), tenant.getId())).value("society", Value.text("Green Park")).build())));
        nts.process(society());
        assertThat(nts.request(society(), "DUES_REMINDER", "t:noflat:1").get("recipient_count")).isEqualTo(0);
        assertThat(inbox(newOwner)).isEmpty();
    }
}
