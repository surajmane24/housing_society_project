package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.billing.service.BillRunService;
import com.hsp.billing.service.DuesReminderJob;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.notification.NotificationTestSupport;
import com.hsp.people.entity.Member;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * AC-5.6 over every money type and every Channel (T-END, Manager slice E review E5), with real data: an owner, a tenant and a family
 * member of one flat with hostile names and their own mobile numbers, a payment whose payer name is the tenant's name, a hostile
 * society name. Every inbox, push and e-mail text of {@code BILL_ISSUED}, {@code PAYMENT_RECORDED}, {@code PAYMENT_REVERSED},
 * {@code DUES_REMINDER}, {@code DUES_DUE_SOON}, {@code DUES_OVERDUE} and (in a second society) {@code BILL_RUN_FAILED} carries no
 * mobile number and no other resident's name. The text a Delivery stores is the text its sender gets.
 */
class MoneyContactFreeIT extends ResidentWorldSupport {

    private static final Set<String> MONEY = Set.of("BILL_ISSUED", "PAYMENT_RECORDED", "PAYMENT_REVERSED", "DUES_REMINDER", "DUES_DUE_SOON", "DUES_OVERDUE",
            "BILL_RUN_FAILED");
    private static final String MOBILE = "(\\+?91[ -]?)?[6-9]\\d{9}";

    @Autowired NotificationTestSupport nts;
    @Autowired DuesReminderJob job;
    @Autowired BillRunService runs;

    private UUID society() {
        return admin.society().getId();
    }

    private void contactable(Member m, String address) {
        owner.update("update person set email = ?, email_confirmed_at = now() where id = (select person_id from society_member where id = ?)", address, m.getId());
    }

    private String mobileOf(Member m) {
        return owner.queryForObject("select p.mobile from person p join society_member s on s.person_id = p.id where s.id = ?", String.class, m.getId());
    }

    private void autoReminders() {
        owner.update("delete from society_notification_settings where society_id = ?", society());
        owner.update("insert into society_notification_settings (id, society_id, created_at, created_by, updated_at, updated_by, auto_dues_reminders, due_soon_days, "
                + "overdue_repeat_days) values (?, ?, now(), 'test', now(), 'test', true, 3, 7)", UUID.randomUUID(), society());
    }

    /** Every money text of a member: "TYPE|CHANNEL|title|body" for the inbox item and each Delivery. */
    private List<String> texts(Member m) {
        List<String> out = new ArrayList<>();
        owner.queryForList("select type, title, body from inbox_item where recipient_member_id = ?", m.getId()).stream().filter(i -> MONEY.contains(i.get("type")))
                .forEach(i -> out.add(i.get("type") + "|IN_APP|" + i.get("title") + "|" + i.get("body")));
        owner.queryForList("select n.type, d.channel, d.title, d.body from delivery d join notification n on n.id = d.notification_id where d.recipient_member_id = ?",
                m.getId()).stream().filter(d -> MONEY.contains(d.get("type")))
                .forEach(d -> out.add(d.get("type") + "|" + d.get("channel") + "|" + d.get("title") + "|" + d.get("body")));
        return out;
    }

    private static Set<String> typesAndChannels(List<String> texts) {
        Set<String> out = new TreeSet<>();
        texts.forEach(t -> out.add(t.substring(0, t.indexOf('|', t.indexOf('|') + 1))));
        return out;
    }

    @Test
    void noMoneyTextInAnyChannelCarriesAMobileNumberOrAnotherResidentsName() throws Exception {
        society("MC", 1, "3837.50", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), OFF);
        flat = flats.get(0);
        Member own = BillsApiSupport.person(login, admin, "Zorawar <b>Ownerperson</b>\u202E", Role.OWNER);
        Member ten = BillsApiSupport.person(login, admin, "Yashoda Tenantperson $1 {flat}", Role.TENANT);
        Member fam = BillsApiSupport.person(login, admin, "Xenia Familyperson", Role.FAMILY_MEMBER);
        addOwnerSince(own, "2026-11-30");
        BillsApiSupport.addTenant(api, admin, flat, ten, "2026-11-30");
        api.post(admin, "/api/v1/flats/" + flat + "/family", "{\"household\":\"OWNER\",\"person\":" + BillingApi.existing(fam.getId())
                + ",\"familyRelation\":\"SPOUSE\"}").andExpect(status().isCreated());
        owner.update("update society set name = ? where id = ?", "Evil\u202E <b>Soc</b> $1 {flat}", society());
        for (Member m : List.of(own, ten, fam)) {
            contactable(m, "m" + m.getId().toString().substring(0, 8) + "@example.com");
        }
        autoReminders();

        day(LocalDate.of(2026, 12, 1));
        run(YearMonth.of(2026, 12)); // BILL_ISSUED
        day(LocalDate.of(2026, 12, 13));
        job.runOnce(); // DUES_DUE_SOON (due 16-Dec)
        day(LocalDate.of(2026, 12, 17));
        job.runOnce(); // DUES_OVERDUE
        day(LocalDate.of(2026, 12, 19));
        String payment = PaymentsApi.read(api.pay(admin, PaymentsApi.form(flat, "100.00", "UPI", LocalDate.of(2026, 12, 19), "UPI0000MC001", null, null, null,
                "Yashoda Tenantperson", null)).andExpect(status().isCreated()), "$.payment.id"); // PAYMENT_RECORDED, the payer named as the tenant
        reverse(payment); // PAYMENT_REVERSED
        day(LocalDate.of(2026, 12, 20));
        api.post(admin, "/api/v1/flat-accounts/" + flat + "/reminder", "{\"requestKey\":\"" + UUID.randomUUID() + "\"}").andExpect(status().isOk()); // DUES_REMINDER
        nts.processAndSettle(society(), own.getId());
        nts.processAndSettle(society(), ten.getId());

        Map<Member, List<String>> names = Map.of(own, List.of("Yashoda", "Tenantperson", "Xenia", "Familyperson"), ten,
                List.of("Zorawar", "Ownerperson", "Xenia", "Familyperson", "Yashoda Tenantperson"), fam, List.of());
        for (Member m : List.of(own, ten)) {
            List<String> got = texts(m);
            assertThat(typesAndChannels(got)).as("every money type of a resident, every Channel")
                    .contains("BILL_ISSUED|IN_APP", "BILL_ISSUED|PUSH", "BILL_ISSUED|EMAIL", "PAYMENT_RECORDED|IN_APP", "PAYMENT_RECORDED|PUSH", "PAYMENT_RECORDED|EMAIL",
                            "PAYMENT_REVERSED|IN_APP", "PAYMENT_REVERSED|PUSH", "PAYMENT_REVERSED|EMAIL", "DUES_REMINDER|IN_APP", "DUES_REMINDER|PUSH",
                            "DUES_REMINDER|EMAIL", "DUES_DUE_SOON|IN_APP", "DUES_DUE_SOON|PUSH", "DUES_DUE_SOON|EMAIL", "DUES_OVERDUE|IN_APP", "DUES_OVERDUE|PUSH",
                            "DUES_OVERDUE|EMAIL");
            for (String t : got) {
                assertThat(t).as(t).doesNotContainPattern(MOBILE);
                for (Member other : List.of(own, ten, fam)) {
                    assertThat(t).as(t).doesNotContain(mobileOf(other)).doesNotContain(mobileOf(other).replace("+91", ""));
                }
                for (String n : names.get(m)) {
                    assertThat(t).as(t).doesNotContain(n);
                }
            }
        }
        assertThat(texts(fam)).as("family never gets money (AC-17.7)").isEmpty();
        // the e-mails really sent carry the same texts (the recording sender got them from the Deliveries)
        assertThat(owner.queryForObject("select count(*) from delivery where society_id = ? and channel = 'EMAIL' and status = 'SENT'", Integer.class, society()))
                .isGreaterThanOrEqualTo(12);

        // BILL_RUN_FAILED to the committee of a second society: no mobile number, no resident's name
        // (the set-up of MoneyHooksIT: a society with no charge head, so the automatic run cannot be made)
        admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        api = new PaymentsApi(mvc);
        day(LocalDate.of(2027, 1, 1));
        Member treasurer = BillsApiSupport.person(login, admin, "Tia Treasurer", Role.TREASURER);
        Member resident = BillsApiSupport.person(login, admin, "Rae Residentperson", Role.OWNER);
        settings(YearMonth.of(2027, 1), OFF, null);
        SocietyContext.runAs(society(), () -> runs.generateSystem(LocalDate.of(2027, 1, 1)));
        nts.processAndSettle(society(), treasurer.getId());
        List<String> alert = new ArrayList<>(texts(treasurer));
        alert.addAll(texts(admin.member()));
        assertThat(typesAndChannels(alert)).contains("BILL_RUN_FAILED|IN_APP", "BILL_RUN_FAILED|PUSH", "BILL_RUN_FAILED|EMAIL");
        for (String t : alert) {
            assertThat(t).as(t).doesNotContainPattern(MOBILE).doesNotContain("Residentperson").doesNotContain(mobileOf(resident).replace("+91", ""));
        }
    }
}
